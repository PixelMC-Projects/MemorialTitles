package cn.pixelmc.memorialtitles.client;

import cn.pixelmc.memorialtitles.MemorialTitles;
import cn.pixelmc.memorialtitles.domain.Model.*;
import cn.pixelmc.memorialtitles.forge.*;

import com.google.gson.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Pure in-world title presentation (frameless overhead + chat prefix) and Hub refresh/unlock
 * bridge.
 */
@Mod.EventBusSubscriber(modid = MemorialTitles.ID, value = Dist.CLIENT)
public final class ClientRuntime {
    public static final Map<UUID, RichText> WORN = new HashMap<>();
    private static final Set<UUID> HIDDEN_HEAD = new HashSet<>(), HIDDEN_CHAT = new HashSet<>();
    public static boolean head;
    public static boolean chat;
    public static String chatPrefix = "[{title}] ";
    public static float scale = 1, offset = .3f;

    public static void receive(String json) {
        JsonObject j = JsonParser.parseString(json).getAsJsonObject();
        String kind = j.get("kind").getAsString();
        JsonElement data = j.get("data");
        switch (kind) {
            case "display" -> {
                Network.DisplayPage page = ModelJson(data, Network.DisplayPage.class);
                if (page.reset()) {
                    WORN.clear();
                    HIDDEN_HEAD.clear();
                    HIDDEN_CHAT.clear();
                }
                head = page.head();
                chat = page.chat();
                chatPrefix = page.chatPrefix();
                scale = page.scale();
                offset = page.offset();
                for (var row : page.rows()) {
                    WORN.put(row.player(), row.text());
                    if (row.head()) HIDDEN_HEAD.remove(row.player());
                    else HIDDEN_HEAD.add(row.player());
                    if (row.chat()) HIDDEN_CHAT.remove(row.player());
                    else HIDDEN_CHAT.add(row.player());
                }
                if (page.reset()) notifyPlayerHubTitlesChanged();
            }
            case "titleUnlocked" -> {
                if (data != null && data.isJsonObject()) {
                    notifyPlayerHubTitlesChanged();
                    notifyPlayerHubTitleUnlocked(data.getAsJsonObject().toString());
                }
            }
            default -> {
                /* Unknown payloads safely ignored. */
            }
        }
    }

    private static void notifyPlayerHubTitlesChanged() {
        try {
            Class.forName("com.pixelmc.hub.client.ClientHubSession")
                    .getMethod("titlesChanged")
                    .invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Optional Hub absent or older version.
        }
    }

    private static void notifyPlayerHubTitleUnlocked(String payloadJson) {
        try {
            Class.forName("com.pixelmc.hub.client.HubTitleUnlockBanner")
                    .getMethod("enqueueFromJson", String.class)
                    .invoke(null, payloadJson);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Optional Hub absent; server already delivered chat notification fallback.
        }
    }

    private static <T> T ModelJson(JsonElement data, Class<T> type) {
        return cn.pixelmc.memorialtitles.domain.Model.JSON.fromJson(data, type);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END) return;
        if (mc.getConnection() == null) {
            WORN.clear();
            HIDDEN_HEAD.clear();
            HIDDEN_CHAT.clear();
            head = false;
            chat = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void name(RenderNameTagEvent e) {
        if (!head || e.getResult() == Event.Result.DENY || !(e.getEntity() instanceof Player p))
            return;
        if (HIDDEN_HEAD.contains(p.getUUID())) return;
        RichText rich = WORN.get(p.getUUID());
        if (rich == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!Minecraft.renderNames() || p == mc.getCameraEntity()) return;
        if (mc.player != null && p.isInvisibleTo(mc.player)) return;
        if (p.isVehicle()) return;
        if (!ForgeHooksClient.isNameplateInRenderDistance(
                p, mc.getEntityRenderDispatcher().distanceToSqr(p))) return;
        var pose = e.getPoseStack();
        var text = Text.render(rich);
        Font font = mc.font;
        boolean seeThrough = !p.isDiscrete();
        float scoreboardOffset =
                p.getScoreboard().getDisplayObjective(2) != null
                                && mc.getEntityRenderDispatcher().distanceToSqr(p) < 100
                        ? .25f
                        : 0;
        pose.pushPose();
        pose.translate(0, p.getNameTagOffsetY() + offset + scoreboardOffset, 0);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-.025f * scale, -.025f * scale, .025f * scale);
        float x = -font.width(text) / 2f;
        int background = (int) (mc.options.getBackgroundOpacity(.25f) * 255) << 24;
        font.drawInBatch(
                text,
                x,
                0,
                0x20ffffff,
                false,
                pose.last().pose(),
                e.getMultiBufferSource(),
                seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL,
                background,
                e.getPackedLight());
        if (seeThrough)
            font.drawInBatch(
                    text,
                    x,
                    0,
                    -1,
                    false,
                    pose.last().pose(),
                    e.getMultiBufferSource(),
                    Font.DisplayMode.NORMAL,
                    0,
                    e.getPackedLight());
        pose.popPose();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void chat(ClientChatReceivedEvent e) {
        if (!chat || e.isSystem() || e.isCanceled()) return;
        if (HIDDEN_CHAT.contains(e.getSender())) return;
        RichText title = WORN.get(e.getSender());
        if (title == null) return;
        String[] parts = chatPrefix.split("\\{title}", -1);
        var prefix = Component.literal(parts[0]).append(Text.render(title));
        if (parts.length > 1) prefix.append(parts[1]);
        e.setMessage(prefix.append(e.getMessage()));
    }

    private ClientRuntime() {}
}
