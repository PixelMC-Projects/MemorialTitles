package cn.pixelmc.memorialtitles.forge;

import static cn.pixelmc.memorialtitles.domain.Model.*;

import cn.pixelmc.memorialtitles.MemorialTitles;
import cn.pixelmc.memorialtitles.client.ClientRuntime;
import cn.pixelmc.memorialtitles.domain.TitlePresentation;

import com.google.gson.*;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.*;

/** Minimal server→client display and unlock-banner sync channel (zero legacy chest/admin RPC). */
public final class Network {
    private static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(
                    new ResourceLocation(MemorialTitles.ID, "titles"),
                    () -> "4",
                    "4"::equals,
                    "4"::equals);

    public static void register() {
        CHANNEL.messageBuilder(Response.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((p, b) -> b.writeUtf(p.json, 262144))
                .decoder(b -> new Response(b.readUtf(262144)))
                .consumerMainThread(
                        (p, c) -> {
                            DistExecutor.unsafeRunWhenOn(
                                    Dist.CLIENT, () -> () -> ClientRuntime.receive(p.json));
                            c.get().setPacketHandled(true);
                        })
                .add();
    }

    public record Response(String json) {}

    public record DisplayRow(UUID player, RichText text, boolean head, boolean chat) {}

    public record DisplayPage(
            boolean reset,
            boolean head,
            boolean chat,
            String chatPrefix,
            float scale,
            float offset,
            List<DisplayRow> rows) {}

    public static void reply(ServerPlayer p, String kind, Object value) {
        if (p == null || p.connection == null) return;
        JsonObject out = new JsonObject();
        out.addProperty("kind", kind);
        out.add("data", JSON.toJsonTree(value));
        String json = JSON.toJson(out);
        if (json.length() > 262144) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Response(json));
    }

    public static void sendUnlockBanner(ServerPlayer player, Title title, RichText fallbackName) {
        if (player == null || player.connection == null) return;
        JsonObject data = new JsonObject();
        data.addProperty("id", title == null ? "" : title.id());
        RichText name = title == null ? fallbackName : title.name();
        data.add("name", JSON.toJsonTree(name));
        data.addProperty("plainName", name == null ? "" : name.plain());
        Presentation pres = title == null ? Presentation.defaults() : title.presentation();
        TitlePresentation.Palette palette = TitlePresentation.resolve(pres);
        data.addProperty("badge", pres.badge());
        data.addProperty("rarity", pres.rarity());
        data.addProperty("rarityLabel", palette.rarityLabel());
        data.addProperty("theme", pres.theme());
        data.addProperty("edition", palette.edition());
        data.addProperty("editionLabel", palette.editionLabel());
        data.addProperty("editionTag", palette.editionTag());
        data.addProperty("editionSubtitle", palette.editionSubtitle());
        data.addProperty("editionSeal", palette.editionSeal());
        reply(player, "titleUnlocked", data);
    }

    public static void syncDisplays(ServerRuntime runtime) {
        if (runtime == null || runtime.server == null || runtime.service == null) return;
        Snapshot s = runtime.service.snapshot();
        Settings settings = s.settings();
        List<DisplayRow> rows = new ArrayList<>();
        for (ServerPlayer p : runtime.server.getPlayerList().getPlayers()) {
            Title worn = s.worn(p.getUUID());
            if (worn == null) continue;
            rows.add(
                    new DisplayRow(
                            p.getUUID(),
                            worn.name(),
                            s.positionAllowed(p.getUUID(), DisplayPosition.HEAD),
                            s.positionAllowed(p.getUUID(), DisplayPosition.CHAT)));
        }
        int pageSize = 80;
        for (ServerPlayer viewer : runtime.server.getPlayerList().getPlayers()) {
            if (rows.isEmpty()) {
                reply(
                        viewer,
                        "display",
                        new DisplayPage(
                                true,
                                settings.head(),
                                settings.chat(),
                                settings.chatPrefix(),
                                settings.headScale(),
                                settings.headOffset(),
                                List.of()));
                continue;
            }
            for (int i = 0; i < rows.size(); i += pageSize) {
                reply(
                        viewer,
                        "display",
                        new DisplayPage(
                                i == 0,
                                settings.head(),
                                settings.chat(),
                                settings.chatPrefix(),
                                settings.headScale(),
                                settings.headOffset(),
                                rows.subList(i, Math.min(rows.size(), i + pageSize))));
            }
        }
    }

    private Network() {}
}
