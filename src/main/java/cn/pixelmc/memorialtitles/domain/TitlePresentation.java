package cn.pixelmc.memorialtitles.domain;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Canonical preset file is shared by the Manager web editor; clients receive resolved metadata. */
public final class TitlePresentation {
    private static final JsonObject PRESETS = load();

    private static JsonObject load() {
        try (InputStream input =
                TitlePresentation.class.getResourceAsStream("/titlePresentationPresets.json")) {
            if (input == null) throw new IOException("Missing title presentation presets");
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private static JsonObject find(String group, String id) {
        for (JsonElement item : PRESETS.getAsJsonArray(group)) {
            JsonObject value = item.getAsJsonObject();
            if (value.get("id").getAsString().equals(id)) return value;
        }
        throw new IllegalArgumentException("未知的称号卡片预设: " + group);
    }

    public static void validate(String badge, String rarity, String theme) {
        validate(badge, rarity, theme, "none");
    }

    public static void validate(String badge, String rarity, String theme, String edition) {
        find("badges", badge);
        find("rarities", rarity);
        find("themes", theme);
        find("editions", edition == null || edition.isEmpty() ? "none" : edition);
    }

    public record Palette(
            int accent,
            int light,
            int rarityColor,
            String rarityLabel,
            String edition,
            String editionLabel,
            String editionTag,
            String editionSubtitle,
            String editionSeal) {}

    public static Palette resolve(Model.Presentation presentation) {
        JsonObject theme = find("themes", presentation.theme()),
                rarity = find("rarities", presentation.rarity()),
                editionObj = find("editions", presentation.edition());
        String editionId = presentation.edition();
        boolean limited = !editionId.equals("none");
        String subtitle =
                limited
                        ? (!presentation.editionSubtitle().isBlank()
                                ? presentation.editionSubtitle().trim()
                                : editionObj.get("subtitle").getAsString())
                        : "";
        String seal =
                limited
                        ? (!presentation.editionSeal().isBlank()
                                ? presentation.editionSeal().trim()
                                : editionObj.get("seal").getAsString())
                        : "";
        return new Palette(
                theme.get("accent").getAsInt(),
                theme.get("light").getAsInt(),
                rarity.get("color").getAsInt(),
                rarity.get("label").getAsString(),
                editionId,
                limited ? editionObj.get("label").getAsString() : "",
                limited ? editionObj.get("tag").getAsString() : "",
                subtitle,
                seal);
    }

    private TitlePresentation() {}
}
