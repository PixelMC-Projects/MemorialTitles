package cn.pixelmc.memorialtitles.forge;

import cn.pixelmc.memorialtitles.domain.Model.RichText;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.*;

public final class Text {
    public static MutableComponent render(RichText text) {
        MutableComponent result = Component.empty();
        for (var g : text.glyphs())
            result.append(
                    Component.literal(g.text())
                            .setStyle(
                                    Style.EMPTY
                                            .withColor(g.color())
                                            .withBold(g.bold())
                                            .withItalic(g.italic())
                                            .withUnderlined(g.underline())
                                            .withStrikethrough(g.strike())));
        return result;
    }

    public static MutableComponent notification(RichText name, boolean granted) {
        ChatFormatting color = granted ? ChatFormatting.GREEN : ChatFormatting.RED;
        return Component.literal(granted ? "你已获得新的称号「" : "你的称号「")
                .withStyle(style -> style.withColor(color).withBold(false))
                .append(render(name))
                .append(
                        Component.literal(granted ? "」" : "」已被移除")
                                .withStyle(style -> style.withColor(color).withBold(false)));
    }

    public static MutableComponent unequippedReminder() {
        return reminderPart("你还没有佩戴用于展示的称号，按 ", 0xf2c66d)
                .append(reminderPart("[H]", 0x5dd4ed))
                .append(reminderPart(" 打开旅人手册前往「我的称号」挑选佩戴。", 0xb6c4d7));
    }

    private static MutableComponent reminderPart(String text, int color) {
        return Component.literal(text).setStyle(Style.EMPTY.withColor(color).withBold(false));
    }

    private Text() {}
}
