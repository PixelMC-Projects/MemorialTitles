package cn.pixelmc.memorialtitles.web;

import static cn.pixelmc.memorialtitles.domain.Model.*;

import cn.pixelmc.memorialtitles.service.*;

import com.google.gson.*;
import com.sun.net.httpserver.*;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * Pure Manager-hosted module routes for MemorialTitles (no standalone HTTP listener or accounts).
 */
public final class AdminWebServer {
    public interface Host {
        Set<UUID> online();

        void mirror();

        CompletableFuture<Void> reload(TitleService.Actor actor);
    }

    private record PlayerRow(
            UUID id,
            String name,
            long joinedAt,
            long lastSeen,
            long ownedCount,
            String equipped,
            boolean online,
            boolean admin,
            long avatarVersion) {}

    private record TitleHolder(UUID id, String name, long acquiredAt, long avatarVersion) {}

    private static final class Failure extends RuntimeException {
        final int status;

        Failure(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private final TitleService service;
    private final Host host;
    private final java.util.function.ToLongFunction<UUID> platformAvatarVersion;

    AdminWebServer(
            TitleService service,
            Host host,
            java.util.function.ToLongFunction<UUID> avatarVersion) {
        this.service = service;
        this.host = host;
        this.platformAvatarVersion = avatarVersion;
    }

    private long avatarVersion(UUID player) {
        return platformAvatarVersion == null ? 0 : platformAvatarVersion.applyAsLong(player);
    }

    static void moduleFailure(HttpExchange exchange, Throwable error) throws IOException {
        Throwable cause = error;
        while (cause.getCause() != null
                && (cause instanceof CompletionException
                        || cause instanceof ExecutionException
                        || cause instanceof java.lang.reflect.InvocationTargetException))
            cause = cause.getCause();
        int status =
                cause instanceof Failure f
                        ? f.status
                        : cause instanceof SecurityException
                                ? 403
                                : cause instanceof IllegalArgumentException
                                                || cause instanceof JsonParseException
                                        ? 400
                                        : cause instanceof TimeoutException
                                                ? 504
                                                : cause instanceof java.sql.SQLException
                                                        ? 503
                                                        : 409;
        String message =
                cause instanceof java.sql.SQLException
                        ? "数据库连接或事务失败，请检查服务端数据库状态"
                        : cause instanceof Failure
                                        || cause instanceof IllegalArgumentException
                                        || cause instanceof IllegalStateException
                                        || cause instanceof SecurityException
                                ? Objects.toString(cause.getMessage(), "请求无效")
                                : "操作失败，请查看服务端日志或稍后重试";
        json(exchange, status, Map.of("error", message));
    }

    /** Invoked only after the platform authenticates the actor and validates CSRF. */
    void moduleApi(HttpExchange e, String path, TitleService.Actor actor) throws Exception {
        TitleService.requireAdmin(service.snapshot(), actor);
        boolean post = e.getRequestMethod().equals("POST");
        if (!post && !e.getRequestMethod().equals("GET")) throw new Failure(405, "不支持的请求方法");
        Snapshot s = service.snapshot();
        Map<String, String> q = query(e);
        if (path.equals("/api/state") && !post) {
            Map<String, Long> holders = new HashMap<>();
            s.owned().values().stream()
                    .filter(o -> s.players().containsKey(o.player()))
                    .forEach(o -> holders.merge(o.title(), 1L, Long::sum));
            json(
                    e,
                    200,
                    Map.of(
                            "titles",
                            s.titles().values().stream()
                                    .sorted(
                                            Comparator.comparingLong(Title::createdAt)
                                                    .reversed()
                                                    .thenComparing(Title::id))
                                    .toList(),
                            "holderCounts",
                            holders,
                            "settings",
                            s.settings(),
                            "health",
                            health(s),
                            "stamp",
                            TitleService.definitionsStamp(s),
                            "identities",
                            s.players().values().stream()
                                    .collect(
                                            java.util.stream.Collectors.toMap(
                                                    p -> p.id().toString(), Profile::name))));
            return;
        }
        if (path.equals("/api/titles") && post) {
            JsonObject b = body(e);
            JsonObject value = b.getAsJsonObject("title");
            long revision = b.get("expectedRevision").getAsLong();
            if (revision < 0) throw new IllegalArgumentException("修订号无效");
            if (!value.has("id") || value.get("id").getAsString().isBlank()) {
                if (revision != 0) throw new IllegalArgumentException("称号资料已失效，请重新载入");
                value.addProperty("id", "title_" + UUID.randomUUID().toString().replace("-", ""));
            }
            Title title = JSON.fromJson(value, Title.class);
            await(service.saveTitle(actor, title, revision));
            host.mirror();
            json(e, 200, Map.of("title", service.snapshot().titles().get(title.id())));
            return;
        }
        if (path.equals("/api/title-holders") && !post) {
            String title = q.getOrDefault("title", "");
            if (title.length() > 64) throw new IllegalArgumentException("称号标识过长");
            if (!s.titles().containsKey(title)) throw new Failure(404, "称号已不存在，请刷新称号档案");
            var collator = java.text.Collator.getInstance(Locale.CHINA);
            collator.setStrength(java.text.Collator.PRIMARY);
            List<TitleHolder> all =
                    s.owned().values().stream()
                            .filter(
                                    o ->
                                            o.title().equals(title)
                                                    && s.players().containsKey(o.player()))
                            .map(
                                    o -> {
                                        Profile p = s.players().get(o.player());
                                        return new TitleHolder(
                                                p.id(),
                                                p.name(),
                                                o.acquiredAt(),
                                                avatarVersion(p.id()));
                                    })
                            .sorted(
                                    Comparator.comparing(TitleHolder::name, collator)
                                            .thenComparing(TitleHolder::name)
                                            .thenComparing(TitleHolder::id))
                            .toList();
            int size = integer(q, "size", 20, 1, 100),
                    page =
                            Math.min(
                                    integer(q, "page", 0, 0, 100000),
                                    Math.max(0, (all.size() - 1) / size));
            json(
                    e,
                    200,
                    Map.of(
                            "rows",
                            all.subList(page * size, Math.min(all.size(), (page + 1) * size)),
                            "total",
                            all.size(),
                            "page",
                            page,
                            "size",
                            size));
            return;
        }
        if (path.equals("/api/title-delete/preview") && post) {
            JsonObject b = body(e);
            json(e, 200, await(service.titleDeletePreview(actor, text(b, "title", 64))));
            return;
        }
        if (path.equals("/api/title-delete/confirm") && post) {
            JsonObject b = body(e);
            int removed =
                    await(
                            service.deleteTitle(
                                    actor,
                                    text(b, "title", 64),
                                    text(b, "stamp", 64),
                                    text(b, "confirmName", 160)));
            host.mirror();
            json(e, 200, Map.of("ok", true, "removedHolders", removed));
            return;
        }
        if (path.equals("/api/players") && !post) {
            String search = q.getOrDefault("q", "").toLowerCase(Locale.ROOT);
            if (search.length() > 128) throw new IllegalArgumentException("搜索文字过长");
            String presence =
                    q.getOrDefault(
                            "presence",
                            q.getOrDefault("online", "false").equals("true") ? "online" : "all");
            String sort = q.getOrDefault("sort", "status"),
                    direction = q.getOrDefault("direction", "asc");
            if (!Set.of("all", "online", "offline").contains(presence)
                    || !Set.of("status", "name", "ownedCount", "equipped", "lastSeen")
                            .contains(sort)
                    || !Set.of("asc", "desc").contains(direction))
                throw new IllegalArgumentException("玩家分类或排序无效");
            Set<UUID> online = host.online();
            Map<UUID, Long> counts = new HashMap<>();
            s.owned().values().forEach(o -> counts.merge(o.player(), 1L, Long::sum));
            var collator = java.text.Collator.getInstance(Locale.CHINA);
            collator.setStrength(java.text.Collator.PRIMARY);
            Comparator<PlayerRow> byName = (a, b) -> compareNames(a.name(), b.name(), collator);
            byName = byName.thenComparing(PlayerRow::name).thenComparing(PlayerRow::id);
            boolean descending = direction.equals("desc");
            Comparator<PlayerRow> order =
                    switch (sort) {
                        case "name" ->
                                (a, b) ->
                                        compareNames(a.name(), b.name(), collator)
                                                * (descending ? -1 : 1);
                        case "ownedCount" -> Comparator.comparingLong(PlayerRow::ownedCount);
                        case "lastSeen" ->
                                (a, b) ->
                                        compareOptional(
                                                a.lastSeen() <= 0 ? null : a.lastSeen(),
                                                b.lastSeen() <= 0 ? null : b.lastSeen(),
                                                descending);
                        case "equipped" ->
                                (a, b) ->
                                        compareTitleNames(
                                                s.titles().get(a.equipped()),
                                                s.titles().get(b.equipped()),
                                                collator,
                                                descending);
                        default -> Comparator.comparing(PlayerRow::online).reversed();
                    };
            if (descending && (sort.equals("ownedCount") || sort.equals("status")))
                order = order.reversed();
            order = order.thenComparing(byName);
            long onlineCount = s.players().keySet().stream().filter(online::contains).count();
            List<PlayerRow> all =
                    s.players().values().stream()
                            .filter(
                                    p ->
                                            (p.name() + p.id())
                                                    .toLowerCase(Locale.ROOT)
                                                    .contains(search))
                            .filter(
                                    p ->
                                            presence.equals("all")
                                                    || online.contains(p.id())
                                                            == presence.equals("online"))
                            .map(
                                    p ->
                                            new PlayerRow(
                                                    p.id(),
                                                    p.name(),
                                                    p.joinedAt(),
                                                    p.lastSeen(),
                                                    counts.getOrDefault(p.id(), 0L),
                                                    s.equipped().getOrDefault(p.id(), ""),
                                                    online.contains(p.id()),
                                                    s.admins().contains(p.id()),
                                                    avatarVersion(p.id())))
                            .sorted(order)
                            .toList();
            int size = integer(q, "size", 20, 1, 100),
                    page =
                            Math.min(
                                    integer(q, "page", 0, 0, 100000),
                                    Math.max(0, (all.size() - 1) / size));
            json(
                    e,
                    200,
                    Map.of(
                            "rows",
                            all.subList(page * size, Math.min(all.size(), (page + 1) * size)),
                            "total",
                            all.size(),
                            "page",
                            page,
                            "size",
                            size,
                            "presenceCounts",
                            Map.of(
                                    "all",
                                    s.players().size(),
                                    "online",
                                    onlineCount,
                                    "offline",
                                    s.players().size() - onlineCount)));
            return;
        }
        if (path.equals("/api/player-delete/preview") && post) {
            JsonObject b = body(e);
            UUID id = UUID.fromString(text(b, "player", 36));
            json(e, 200, await(service.deletePreview(actor, id)));
            return;
        }
        if (path.equals("/api/player-delete/confirm") && post) {
            JsonObject b = body(e);
            UUID id = UUID.fromString(text(b, "player", 36));
            await(
                    service.deletePlayer(
                            actor, id, text(b, "stamp", 64), text(b, "confirmName", 64)));
            json(e, 200, Map.of("ok", true));
            return;
        }
        if (path.startsWith("/api/players/") && !post) {
            UUID id = UUID.fromString(path.substring("/api/players/".length()));
            Profile profile = s.players().get(id);
            if (profile == null) throw new Failure(404, "玩家未登记");
            json(
                    e,
                    200,
                    Map.of(
                            "profile",
                            profile,
                            "owned",
                            s.collection(id, actor.player(), true),
                            "equipped",
                            s.equipped().getOrDefault(id, ""),
                            "online",
                            host.online().contains(id),
                            "avatarVersion",
                            avatarVersion(id),
                            "receipts",
                            s.receipts().values().stream()
                                    .filter(v -> v.player().equals(id))
                                    .toList()));
            return;
        }
        if (path.equals("/api/grants") && post) {
            JsonObject b = body(e);
            List<UUID> ids = new ArrayList<>();
            for (JsonElement id : b.getAsJsonArray("players")) {
                if (ids.size() >= 1000) throw new IllegalArgumentException("单次最多1000名玩家");
                ids.add(UUID.fromString(id.getAsString()));
            }
            String mode = text(b, "mode", 10);
            if (!Set.of("grant", "revoke").contains(mode))
                throw new IllegalArgumentException("操作类型无效");
            int count =
                    await(
                            mode.equals("grant")
                                    ? service.grant(
                                            actor,
                                            ids,
                                            text(b, "title", 64),
                                            text(b, "reason", 2048))
                                    : service.revoke(
                                            actor,
                                            ids,
                                            text(b, "title", 64),
                                            text(b, "reason", 2048)));
            json(e, 200, Map.of("count", count));
            return;
        }
        if (path.equals("/api/settings") && post) {
            JsonObject b = body(e);
            Settings expected =
                    Objects.requireNonNull(
                            JSON.fromJson(b.get("expected"), Settings.class), "须提供原设置");
            await(
                    service.settings(
                            actor, JSON.fromJson(b.get("settings"), Settings.class), expected));
            host.mirror();
            json(e, 200, Map.of("settings", service.snapshot().settings()));
            return;
        }
        if (path.equals("/api/history") && !post) {
            json(
                    e,
                    200,
                    await(
                            service.searchHistory(
                                    actor,
                                    q.getOrDefault("q", ""),
                                    q.getOrDefault("action", ""),
                                    q.getOrDefault("player", ""),
                                    q.getOrDefault("title", ""),
                                    integer(q, "page", 0, 0, 100000),
                                    integer(q, "size", 20, 1, 100))));
            return;
        }
        if (path.startsWith("/api/history/") && path.endsWith("/changes") && !post) {
            long audit =
                    Long.parseLong(
                            path.substring(
                                    "/api/history/".length(), path.length() - "/changes".length()));
            json(e, 200, Map.of("rows", await(service.changes(actor, audit))));
            return;
        }
        if (path.equals("/api/undo") && post) {
            JsonObject b = body(e);
            if (!b.has("confirm") || !b.get("confirm").getAsBoolean())
                throw new Failure(400, "请先确认要撤回的具体改动");
            await(service.undo(actor, b.get("change").getAsLong()));
            host.mirror();
            json(e, 200, Map.of("ok", true));
            return;
        }
        if (path.equals("/api/definitions") && !post) {
            e.getResponseHeaders()
                    .set("Content-Disposition", "attachment; filename=\"definitions.json\"");
            json(e, 200, definitions(s));
            return;
        }
        if ((path.equals("/api/definitions/preview") || path.equals("/api/definitions/apply"))
                && post) {
            JsonObject b = body(e);
            Definitions d = JSON.fromJson(b.get("definitions"), Definitions.class);
            validateDefinitions(s, d);
            if (path.endsWith("/apply")) {
                await(service.reload(actor, d.titles(), d.settings(), text(b, "stamp", 64)));
                host.mirror();
                json(e, 200, Map.of("ok", true));
            } else {
                long added =
                        d.titles().stream().filter(t -> !s.titles().containsKey(t.id())).count();
                json(
                        e,
                        200,
                        Map.of(
                                "stamp",
                                TitleService.definitionsStamp(s),
                                "added",
                                added,
                                "updated",
                                d.titles().size() - added,
                                "retained",
                                s.titles().keySet().stream()
                                        .filter(
                                                id ->
                                                        d.titles().stream()
                                                                .noneMatch(t -> t.id().equals(id)))
                                        .count(),
                                "settingsChanged",
                                !d.settings().equals(s.settings())));
            }
            return;
        }
        if (path.equals("/api/reload") && post) {
            await(host.reload(actor));
            json(e, 200, Map.of("ok", true));
            return;
        }
        throw new Failure(404, "接口不存在");
    }

    public record Definitions(int format, List<Title> titles, Settings settings) {}

    public static Definitions definitions(Snapshot s) {
        return new Definitions(
                1,
                s.titles().values().stream().sorted(Comparator.comparing(Title::id)).toList(),
                s.settings());
    }

    private static void validateDefinitions(Snapshot s, Definitions d) {
        if (d == null
                || d.format() != 1
                || d.titles() == null
                || d.settings() == null
                || d.titles().size() > 10000) throw new IllegalArgumentException("配置格式无效");
        Set<String> ids = new HashSet<>();
        Map<String, Title> merged = new HashMap<>(s.titles());
        for (Title t : d.titles()) {
            if (!ids.add(t.id())) throw new IllegalArgumentException("重复称号ID：" + t.id());
            merged.put(t.id(), t);
        }
        if (!d.settings().reward().isEmpty()) {
            Title t = merged.get(d.settings().reward());
            if (t == null || !t.issuable()) throw new IllegalArgumentException("首登奖励不存在或已停发");
        }
    }

    private Map<String, Object> health(Snapshot s) {
        return Map.of(
                "database",
                service.healthy(),
                "lastSuccess",
                service.lastSuccess(),
                "titles",
                s.titles().size(),
                "players",
                s.players().size(),
                "online",
                host.online().size(),
                "managed",
                service.managed(),
                "version",
                "1.0.0");
    }

    private static int compareNames(String a, String b, java.text.Collator collator) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            boolean digits = Character.isDigit(a.charAt(i)) && Character.isDigit(b.charAt(j));
            int ai = i + 1, bj = j + 1;
            while (ai < a.length()
                    && Character.isDigit(a.charAt(ai)) == Character.isDigit(a.charAt(i))) ai++;
            while (bj < b.length()
                    && Character.isDigit(b.charAt(bj)) == Character.isDigit(b.charAt(j))) bj++;
            int comparison =
                    digits
                            ? new java.math.BigInteger(a.substring(i, ai))
                                    .compareTo(new java.math.BigInteger(b.substring(j, bj)))
                            : collator.compare(a.substring(i, ai), b.substring(j, bj));
            if (comparison != 0) return comparison;
            i = ai;
            j = bj;
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }

    private static <T extends Comparable<T>> int compareOptional(T a, T b, boolean descending) {
        if (a == null || b == null) return a == b ? 0 : a == null ? 1 : -1;
        return a.compareTo(b) * (descending ? -1 : 1);
    }

    private static int compareTitleNames(
            Title a, Title b, java.text.Collator collator, boolean descending) {
        String left = a == null ? "" : a.name().plain(), right = b == null ? "" : b.name().plain();
        if (left.isEmpty() || right.isEmpty())
            return left.isEmpty() == right.isEmpty() ? 0 : left.isEmpty() ? 1 : -1;
        return compareNames(left, right, collator) * (descending ? -1 : 1);
    }

    private static <T> T await(CompletableFuture<T> future) throws Exception {
        return future.get(30, TimeUnit.SECONDS);
    }

    private static Map<String, String> query(HttpExchange e) {
        Map<String, String> out = new HashMap<>();
        String raw = e.getRequestURI().getRawQuery();
        if (raw != null)
            for (String pair : raw.split("&")) {
                String[] v = pair.split("=", 2);
                out.put(
                        URLDecoder.decode(v[0], StandardCharsets.UTF_8),
                        v.length == 1 ? "" : URLDecoder.decode(v[1], StandardCharsets.UTF_8));
            }
        return out;
    }

    private static int integer(Map<String, String> q, String name, int fallback, int min, int max) {
        int value = Integer.parseInt(q.getOrDefault(name, Integer.toString(fallback)));
        if (value < min || value > max) throw new IllegalArgumentException("分页范围无效");
        return value;
    }

    private static String text(JsonObject b, String key, int max) {
        if (b == null
                || !b.has(key)
                || !b.get(key).isJsonPrimitive()
                || !b.getAsJsonPrimitive(key).isString())
            throw new IllegalArgumentException("缺少文字字段：" + key);
        String value = b.get(key).getAsString();
        check(value, max);
        return value;
    }

    private static JsonObject body(HttpExchange e) throws Exception {
        byte[] bytes = e.getRequestBody().readNBytes(8 * 1024 * 1024 + 1);
        if (bytes.length > 8 * 1024 * 1024) throw new Failure(413, "请求超过8MiB");
        String raw = new String(bytes, StandardCharsets.UTF_8);
        int depth = 0;
        boolean string = false, escape = false;
        for (char c : raw.toCharArray()) {
            if (string) {
                if (escape) escape = false;
                else if (c == '\\') escape = true;
                else if (c == '\"') string = false;
            } else if (c == '\"') string = true;
            else if (c == '{' || c == '[') {
                if (++depth > 32) throw new IllegalArgumentException("JSON嵌套过深");
            } else if (c == '}' || c == ']') depth--;
        }
        return JsonParser.parseString(raw).getAsJsonObject();
    }

    private static void json(HttpExchange e, int status, Object value) throws IOException {
        bytes(
                e,
                status,
                JSON.toJson(value).getBytes(StandardCharsets.UTF_8),
                "application/json; charset=utf-8");
    }

    private static void bytes(HttpExchange e, int status, byte[] value, String type)
            throws IOException {
        e.getResponseHeaders().set("Content-Type", type);
        e.sendResponseHeaders(status, value.length);
        try (OutputStream out = e.getResponseBody()) {
            out.write(value);
        }
    }
}
