package cn.pixelmc.memorialtitles;

import static cn.pixelmc.memorialtitles.domain.Model.*;

import cn.pixelmc.memorialtitles.domain.TitlePresentation;
import cn.pixelmc.memorialtitles.service.PlayerHubView;

import com.google.gson.*;

import java.util.*;

public final class TitleLogicTests {
    public static void main(String[] args) {
        testPresentationBackwardCompat();
        testRetiredUnownedHiddenFromCatalogue();
        testFellowCollectorsAndPrivacy();
        testPublicPlayerTitlesPrivacy();
        testValidationRules();
        System.out.println("TitleLogicTests: ALL PASSED");
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void testPresentationBackwardCompat() {
        Presentation legacy =
                JSON.fromJson(
                        "{\"badge\":\"star\",\"rarity\":\"rare\",\"theme\":\"blue\"}",
                        Presentation.class);
        check(legacy.edition().equals("none"), "legacy edition defaults to none");
        check(!legacy.limited(), "legacy is not limited");
        JsonObject legacySerialized = JSON.toJsonTree(legacy).getAsJsonObject();
        check(
                legacySerialized.keySet().equals(Set.of("badge", "rarity", "theme")),
                "ordinary presentation omits edition fields for 0.5.0-hub.3 compatibility");
        TitlePresentation.Palette legacyPalette = TitlePresentation.resolve(legacy);
        check(legacyPalette.edition().equals("none"), "legacy palette edition none");

        Presentation limited =
                new Presentation("lantern", "edition", "rose", "vermilion", "2027 新春特装", "岁禧典藏");
        check(limited.limited(), "vermilion is limited");
        JsonObject limitedSerialized = JSON.toJsonTree(limited).getAsJsonObject();
        check(
                limitedSerialized
                        .keySet()
                        .equals(
                                Set.of(
                                        "badge",
                                        "rarity",
                                        "theme",
                                        "edition",
                                        "editionSubtitle",
                                        "editionSeal")),
                "limited presentation serializes edition fields");
        Presentation limitedRoundTrip = JSON.fromJson(limitedSerialized, Presentation.class);
        check(limitedRoundTrip.equals(limited), "limited presentation round-trips");
        TitlePresentation.Palette palette =
                TitlePresentation.resolve(
                        new Presentation(
                                "lantern", "edition", "rose", "vermilion", "2027 新春特装", ""));
        check(palette.editionLabel().equals("洒金红宣"), "edition label");
        check(palette.editionTag().equals("节日绝版"), "edition tag");
        check(palette.editionSubtitle().equals("2027 新春特装"), "custom subtitle");
        check(palette.editionSeal().equals("岁禧典藏"), "default seal fallback");
    }

    private static void testRetiredUnownedHiddenFromCatalogue() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        Title active =
                new Title(
                        "t_active",
                        RichText.plain("常驻"),
                        "desc",
                        "src",
                        "acq",
                        "纪念",
                        1,
                        0,
                        true,
                        true,
                        1,
                        100,
                        Presentation.defaults());
        Title retired =
                new Title(
                        "t_retired",
                        RichText.plain("绝版"),
                        "desc",
                        "src",
                        "acq",
                        "节日限定",
                        2,
                        0,
                        true,
                        false,
                        1,
                        200,
                        new Presentation("lantern", "edition", "rose", "vermilion", "", ""));
        Snapshot snap =
                new Snapshot(
                        Map.of(active.id(), active, retired.id(), retired),
                        Map.of(
                                alice,
                                new Profile(alice, "Alice", 1, 1),
                                bob,
                                new Profile(bob, "Bob", 1, 1)),
                        Map.of(
                                new Key(alice, retired.id()),
                                new Owned(alice, retired.id(), 1000, true, true)),
                        Map.of(),
                        Set.of(),
                        Map.of(),
                        Settings.defaults());
        check(snap.catalogue(alice).size() == 2, "owner still sees retired title");
        check(
                snap.catalogue(bob).size() == 1
                        && snap.catalogue(bob).get(0).id().equals("t_active"),
                "non-owner does not see retired title occupying unowned slot");
    }

    private static void testFellowCollectorsAndPrivacy() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID charlie = UUID.randomUUID();
        Title t =
                new Title(
                        "spring",
                        RichText.plain("岁首守灯"),
                        "desc",
                        "src",
                        "acq",
                        "节日限定",
                        1,
                        0,
                        true,
                        true,
                        1,
                        100,
                        new Presentation("lantern", "edition", "rose", "vermilion", "", ""));
        Snapshot snap =
                new Snapshot(
                        Map.of(t.id(), t),
                        Map.of(
                                alice, new Profile(alice, "Alice", 1, 1),
                                bob, new Profile(bob, "Bob", 1, 1),
                                charlie, new Profile(charlie, "Charlie", 1, 1)),
                        Map.of(
                                new Key(bob, t.id()), new Owned(bob, t.id(), 100, true, true),
                                new Key(alice, t.id()), new Owned(alice, t.id(), 200, true, true),
                                new Key(charlie, t.id()),
                                        new Owned(charlie, t.id(), 300, false, true)),
                        Map.of(alice, t.id()),
                        Set.of(),
                        Map.of(),
                        Settings.defaults());
        JsonObject page = PlayerHubView.page(snap, alice, null, 20);
        check(page.get("publicCollectionVisible").getAsBoolean(), "alice collection public");
        JsonObject row = page.getAsJsonArray("titles").get(0).getAsJsonObject();
        check(row.get("holders").getAsInt() == 3, "holders count includes all owners");
        check(row.get("serial").getAsInt() == 2, "alice is chronological #2");
        JsonArray fellows = row.getAsJsonArray("fellowCollectors");
        check(
                fellows.size() == 1
                        && fellows.get(0).getAsJsonObject().get("name").getAsString().equals("Bob"),
                "only public non-self fellow collector exposed; private Charlie hidden");
    }

    private static void testPublicPlayerTitlesPrivacy() {
        UUID alice = UUID.randomUUID();
        UUID charlie = UUID.randomUUID();
        Title t =
                new Title(
                        "spring",
                        RichText.plain("岁首守灯"),
                        "desc",
                        "src",
                        "acq",
                        "节日限定",
                        1,
                        0,
                        true,
                        true,
                        1,
                        100,
                        Presentation.defaults());
        Snapshot snap =
                new Snapshot(
                        Map.of(t.id(), t),
                        Map.of(
                                alice,
                                new Profile(alice, "Alice", 1, 1),
                                charlie,
                                new Profile(charlie, "Charlie", 1, 1)),
                        Map.of(
                                new Key(charlie, t.id()),
                                new Owned(charlie, t.id(), 300, false, true)),
                        Map.of(),
                        Set.of(),
                        Map.of(),
                        Settings.defaults());
        JsonObject otherView = PlayerHubView.playerTitles(snap, alice, charlie);
        check(!otherView.get("publicVisible").getAsBoolean(), "charlie private");
        check(
                otherView.getAsJsonArray("titles").isEmpty(),
                "other player sees zero private titles");
        JsonObject selfView = PlayerHubView.playerTitles(snap, charlie, charlie);
        check(selfView.getAsJsonArray("titles").size() == 1, "self still sees own titles");
    }

    private static void testValidationRules() {
        JsonObject pub = new JsonObject();
        pub.addProperty("visible", false);
        pub.addProperty("expectedRevision", "abc");
        PlayerHubView.validate("publicCollection", pub);

        JsonObject claim = new JsonObject();
        claim.addProperty("titleId", "spring");
        claim.addProperty("operationId", "op-123");
        PlayerHubView.validate("claim", claim);

        JsonObject pt = new JsonObject();
        pt.addProperty("playerId", UUID.randomUUID().toString());
        PlayerHubView.validate("playerTitles", pt);
    }
}
