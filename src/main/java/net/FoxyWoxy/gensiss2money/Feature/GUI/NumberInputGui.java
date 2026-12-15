package net.FoxyWoxy.gensiss2money.Feature.GUI;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.AnvilInputGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * An anvil the player types a number into. The right-hand result slot shows what the text means (or what is wrong
 * with it) and clicking it confirms. Closing the anvil with Esc just cancels.
 *
 * The caller passes a parser (text -> Parsed) and gets the number back through onValue. onValue is expected to open
 * the next screen, since confirming closes the anvil.
 */
public class NumberInputGui extends AnvilInputGui {

    /** Either a value with a short description of it, or an error message. */
    public record Parsed(long value, String shown, String error) {
        public static Parsed ok(long value, String shown) { return new Parsed(value, shown, null); }
        public static Parsed bad(String error) { return new Parsed(0, null, error); }
    }

    private final Function<String, Parsed> parser;
    private final Consumer<Long> onValue;

    public NumberInputGui(ServerPlayer player, String title, String initial, List<String> hints,
                          Function<String, Parsed> parser, Consumer<Long> onValue) {
        super(player, false);
        this.parser = parser;
        this.onValue = onValue;

        setTitle(Component.literal(title));
        setDefaultInputValue(initial);

        GuiElementBuilder info = new GuiElementBuilder(Items.PAPER)
                .setName(Component.literal("Type a number").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withItalic(false)));
        for (String h : hints) {
            info.addLoreLine(Component.literal(h).withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)));
        }
        setSlot(1, info);
        preview(initial);
    }

    @Override
    public void onInput(String input) {
        preview(input);
    }

    private void preview(String text) {
        Parsed p = parser.apply(text == null ? "" : text);
        if (p.error() != null) {
            setSlot(2, new GuiElementBuilder(Items.BARRIER)
                    .setName(Component.literal(p.error()).withStyle(s -> s.withColor(ChatFormatting.RED).withItalic(false))));
        } else {
            setSlot(2, new GuiElementBuilder(Items.LIME_STAINED_GLASS_PANE)
                    .setName(Component.literal("Confirm: " + p.shown()).withStyle(s -> s.withColor(ChatFormatting.GREEN).withItalic(false)))
                    .setCallback(() -> onValue.accept(p.value())));
        }
    }

    // ---------------- parsers ----------------

    /**
     * Whole numbers. Accepts 64, 1,000, 2s (2 stacks of 64) and 1.5k style "k" (x1000, whole result only).
     * Must be between 1 and max.
     */
    public static Parsed parseAmount(String text, long max) {
        String t = text.trim().toLowerCase().replace(",", "").replace("_", "").replace(" ", "");
        if (t.isEmpty()) return Parsed.bad("Type a number");
        long mult = 1;
        if (t.endsWith("k")) { mult = 1000; t = t.substring(0, t.length() - 1); }
        else if (t.endsWith("s")) { mult = 64; t = t.substring(0, t.length() - 1); }
        try {
            BigDecimal d = new BigDecimal(t).multiply(BigDecimal.valueOf(mult));
            if (d.stripTrailingZeros().scale() > 0) return Parsed.bad("Whole numbers only");
            long v = d.longValueExact();
            if (v < 1) return Parsed.bad("Must be at least 1");
            if (v > max) return Parsed.bad("Most allowed: " + max);
            return Parsed.ok(v, v + (v == 1 ? " item" : " items"));
        } catch (NumberFormatException | ArithmeticException e) {
            return Parsed.bad("Not a number");
        }
    }

    /**
     * A price per item. "1.25" or "$1.25" = dollars, "75c" = cents. Rounded to a whole cent.
     * The value returned is in CENTS, between minCents and maxCents.
     */
    public static Parsed parsePrice(String text, long minCents, long maxCents) {
        String t = text.trim().toLowerCase().replace(",", "").replace("$", "").replace(" ", "");
        if (t.isEmpty()) return Parsed.bad("Type a price");
        boolean cents = t.endsWith("c");
        if (cents) t = t.substring(0, t.length() - 1);
        try {
            BigDecimal d = new BigDecimal(t);
            if (!cents) d = d.movePointRight(2);
            long c = d.setScale(0, RoundingMode.HALF_UP).longValueExact();
            if (c < minCents || c > maxCents) {
                return Parsed.bad("Allowed: " + Cash.fmt(minCents) + " to " + Cash.fmt(maxCents));
            }
            return Parsed.ok(c, Cash.fmt(c) + " each");
        } catch (NumberFormatException | ArithmeticException e) {
            return Parsed.bad("Not a price");
        }
    }
}