package cn.pixelmc.memorialtitles.forge;

import cn.pixelmc.memorialtitles.api.MemorialTitlesApi;
import cn.pixelmc.memorialtitles.domain.Model.*;
import cn.pixelmc.memorialtitles.service.*;

import com.mojang.logging.LogUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.*;

import java.util.*;
import java.util.concurrent.*;

/** Lean Manager-hosted game runtime: syncs TAB/display state, unlock banners, and Hub API. */
public final class ServerRuntime {
    public static volatile ServerRuntime current;
    public TitleService service;
    public MinecraftServer server;
    private volatile Set<UUID> online = Set.of();
    private long nextRefresh;
    private boolean refreshing;
    private final TabAdapter tab = new TabAdapter();
    private long nextTab;
    private long nextReminderCheck = System.nanoTime();
    private final Map<UUID, String> pendingLogins = new HashMap<>();
    private static final long JOIN_NOTIFICATION_DELAY = TimeUnit.SECONDS.toNanos(10);
    private final Map<UUID, NotificationSession> notificationSessions = new HashMap<>();

    private static final class NotificationSession {
        final ServerPlayer player;
        final long readyAfter;
        long pollAfter;
        boolean polling;
        final UnequippedTitleReminder reminder;

        NotificationSession(ServerPlayer player, long now) {
            this.player = player;
            reminder = new UnequippedTitleReminder(now);
            readyAfter = now + JOIN_NOTIFICATION_DELAY;
            pollAfter = readyAfter;
        }
    }

    @SubscribeEvent
    public void starting(ServerStartedEvent e) {
        current = this;
        server = e.getServer();
        try {
            service = TitleService.remoteService();
            MemorialTitlesApi.attach(service);
            cn.pixelmc.memorialtitles.api.PlayerHubApi.attach(
                    service, id -> online.contains(id) && RemoteGateway.admitted(id));
            TitleService source = service;
            MinecraftServer liveServer = server;
            service.listen(
                    s ->
                            liveServer.execute(
                                    () -> {
                                        if (current != this || service != source) return;
                                        long noticeNow = System.nanoTime();
                                        for (NotificationSession session :
                                                notificationSessions.values())
                                            session.pollAfter =
                                                    Math.min(
                                                            session.pollAfter,
                                                            Math.max(
                                                                    noticeNow, session.readyAfter));
                                        Network.syncDisplays(this);
                                        tab.update(this);
                                        for (ServerPlayer p : server.getPlayerList().getPlayers())
                                            p.refreshTabListName();
                                    }));
            refresh();
        } catch (Exception error) {
            LogUtils.getLogger().error("MemorialTitles 托管初始化失败（游戏继续运行）", error);
        }
    }

    @SubscribeEvent
    public void stopping(ServerStoppingEvent e) {
        notificationSessions.clear();
        if (service != null) service.close();
        MemorialTitlesApi.attach(null);
        cn.pixelmc.memorialtitles.api.PlayerHubApi.attach(null, null);
        current = null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || isFake(p)) return;
        if (!RemoteGateway.admitted(p.getUUID())) return;
        acceptedLogin(p);
    }

    private void acceptedLogin(ServerPlayer p) {
        var joined = new HashSet<>(online);
        joined.add(p.getUUID());
        online = Set.copyOf(joined);
        notificationSessions.put(p.getUUID(), new NotificationSession(p, System.nanoTime()));
        pendingLogins.put(p.getUUID(), p.getGameProfile().getName());
        tryLogin(p.getUUID(), p.getGameProfile().getName());
        if (service != null) Network.syncDisplays(this);
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        notificationSessions.remove(e.getEntity().getUUID());
        pendingLogins.remove(e.getEntity().getUUID());
        var left = new HashSet<>(online);
        left.remove(e.getEntity().getUUID());
        online = Set.copyOf(left);
    }

    public static boolean isFake(ServerPlayer p) {
        if (p instanceof FakePlayer) return true;
        for (Class<?> type = p.getClass(); type != null; type = type.getSuperclass())
            if (Set.of(
                            "dev.dubhe.curtain.features.player.patches.EntityPlayerMPFake",
                            "carpet.patches.EntityPlayerMPFake")
                    .contains(type.getName())) return true;
        return false;
    }

    private void tryLogin(UUID id, String name) {
        if (service == null || !service.healthy()) return;
        service.login(id, name)
                .whenComplete(
                        (v, error) ->
                                server.execute(
                                        () -> {
                                            if (error == null) {
                                                pendingLogins.remove(id);
                                                ServerPlayer p =
                                                        server.getPlayerList().getPlayer(id);
                                                if (p != null) Network.syncDisplays(this);
                                            }
                                        }));
    }

    private void refresh() {
        if (service == null || refreshing) return;
        refreshing = true;
        boolean wasHealthy = service.healthy();
        service.reconnect()
                .whenComplete(
                        (v, error) ->
                                server.execute(
                                        () -> {
                                            refreshing = false;
                                            if (error != null) {
                                                LogUtils.getLogger()
                                                        .warn(
                                                                "MemorialTitles 托管连接暂不可用，将自动重试：{}",
                                                                safeError(error));
                                                return;
                                            }
                                            if (!wasHealthy)
                                                LogUtils.getLogger()
                                                        .info(
                                                                "MemorialTitles 已连接 Manager，{}"
                                                                    + " 个称号，{} 名玩家",
                                                                service.snapshot().titles().size(),
                                                                service.snapshot()
                                                                        .players()
                                                                        .size());
                                            new HashMap<>(pendingLogins).forEach(this::tryLogin);
                                        }));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || server == null || service == null) return;
        long now = System.currentTimeMillis();
        long monotonicNow = System.nanoTime();
        pollNotifications(monotonicNow);
        remindUnequipped(monotonicNow);
        if (now >= nextTab) {
            nextTab = now + 1000;
            tab.update(this);
        }
        if (now >= nextRefresh) {
            nextRefresh = now + 2000;
            refresh();
        }
    }

    private void pollNotifications(long now) {
        if (!service.healthy()) return;
        for (var entry : notificationSessions.entrySet()) {
            UUID id = entry.getKey();
            NotificationSession session = entry.getValue();
            if (session.polling || now - session.pollAfter < 0) continue;
            session.polling = true;
            service.notifications(id)
                    .whenComplete(
                            (messages, error) ->
                                    server.execute(
                                            () -> {
                                                if (!currentSession(id, session)) return;
                                                if (error != null) {
                                                    finishNotificationPoll(session, 30);
                                                    return;
                                                }
                                                for (PlayerNotice message : messages) {
                                                    Title latest =
                                                            service.snapshot()
                                                                    .titles()
                                                                    .get(message.title());
                                                    session.player.sendSystemMessage(
                                                            Text.notification(
                                                                    latest == null
                                                                            ? message.name()
                                                                            : latest.name(),
                                                                    message.granted()));
                                                    if (message.granted())
                                                        Network.sendUnlockBanner(
                                                                session.player,
                                                                latest,
                                                                message.name());
                                                }
                                                if (messages.isEmpty()) {
                                                    finishNotificationPoll(session, 30);
                                                    return;
                                                }
                                                service.acknowledgeNotifications(id, messages)
                                                        .whenComplete(
                                                                (ignored, ackError) ->
                                                                        server.execute(
                                                                                () -> {
                                                                                    if (currentSession(
                                                                                            id,
                                                                                            session))
                                                                                        finishNotificationPoll(
                                                                                                session,
                                                                                                ackError
                                                                                                                == null
                                                                                                        ? 1
                                                                                                        : 30);
                                                                                }));
                                            }));
        }
    }

    private void remindUnequipped(long now) {
        if (now - nextReminderCheck < 0) return;
        nextReminderCheck = now + TimeUnit.SECONDS.toNanos(1);
        if (!service.healthy()) return;
        Snapshot snapshot = service.snapshot();
        for (var entry : notificationSessions.entrySet()) {
            UUID id = entry.getKey();
            NotificationSession session = entry.getValue();
            if (!currentSession(id, session)
                    || pendingLogins.containsKey(id)
                    || !snapshot.players().containsKey(id)
                    || !session.reminder.claim(now)) continue;
            if (UnequippedTitleReminder.shouldRemind(snapshot, id))
                session.player.sendSystemMessage(Text.unequippedReminder());
        }
    }

    private boolean currentSession(UUID id, NotificationSession session) {
        return current == this
                && notificationSessions.get(id) == session
                && server.getPlayerList().getPlayer(id) == session.player;
    }

    private static void finishNotificationPoll(NotificationSession session, int delaySeconds) {
        session.polling = false;
        session.pollAfter = System.nanoTime() + TimeUnit.SECONDS.toNanos(delaySeconds);
    }

    @SubscribeEvent
    public void tabName(PlayerEvent.TabListNameFormat e) {
        if (service == null || tab.active() || !service.snapshot().settings().tab()) return;
        Title t = service.snapshot().displayed(e.getEntity().getUUID(), DisplayPosition.TAB);
        if (t != null)
            e.setDisplayName(
                    Component.literal("[")
                            .append(Text.render(t.name()))
                            .append("] ")
                            .append(
                                    e.getDisplayName() == null
                                            ? e.getEntity().getDisplayName()
                                            : e.getDisplayName()));
    }

    public static String safeError(Throwable error) {
        while (error instanceof CompletionException || error instanceof ExecutionException)
            error = error.getCause();
        if (error instanceof java.sql.SQLException) return "数据库连接/事务失败（详情请检查数据库服务与服务端配置）";
        String msg = error.getMessage();
        return msg == null ? error.getClass().getSimpleName() : msg;
    }
}
