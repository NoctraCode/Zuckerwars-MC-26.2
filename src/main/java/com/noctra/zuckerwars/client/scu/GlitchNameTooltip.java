package com.noctra.zuckerwars.client.scu;

import com.noctra.zuckerwars.registry.ModItems;
import com.mojang.datafixers.util.Either;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/**
 * update5: glitchy animated blue item name with chromatic aberration for WH1T3 M0N5T3R tooltips (client only). The first tooltip
 * line (the name) is replaced by a custom component that draws the name three times: a red copy and a cyan copy offset sideways
 * (wider on glitch frames) and the pulsing blue main text, with random characters swapped for block glyphs on glitch frames and a
 * one-pixel vertical jitter.
 */
public final class GlitchNameTooltip {
    public record Name(String text) implements TooltipComponent {}
    /** update6: M0N5T3R name (light blue, chromatic aberration, speed lines). */
    public record MonsterName(String text) implements TooltipComponent {}

    static final String GLYPHS = "\u2588\u2593\u2592\u2591#%&@$!?/\\";

    public static void onGather(RenderTooltipEvent.GatherComponents e) {
        if (e.getTooltipElements().isEmpty()) return;
        if (e.getItemStack().is(ModItems.M0N5T3R.get())) {
            e.getTooltipElements().set(0, Either.right(new MonsterName(e.getItemStack().getHoverName().getString())));
            return;
        }
        if (!e.getItemStack().is(ModItems.WH1T3_M0N5T3R.get())) return;
        String name = e.getItemStack().getHoverName().getString();
        e.getTooltipElements().set(0, Either.right(new Name(name)));
    }

    public static ClientTooltipComponent create(Name n) { return new Client(n.text()); }

    public static ClientTooltipComponent createMonster(MonsterName n) { return new Speed(n.text()); }

    /** update6: light-blue name with a steady red / cyan split that widens in bursts and speed lines streaming left behind it. */
    static final class Speed implements ClientTooltipComponent {
        final String text;

        Speed(String text) { this.text = text; }

        @Override public int getHeight(Font font) { return 12; }

        @Override public int getWidth(Font font) { return font.width(text) + 18; }

        @Override
        public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
            long ms = net.minecraft.util.Util.getMillis();
            long frame = ms / 50;
            int tw = font.width(text);
            // speed lines: short streaks flowing right-to-left through and behind the name
            for (int i = 0; i < 9; i++) {
                float sp = 0.06f + 0.05f * ScuGeo.hash(i * 37L);
                float ph = ((ms * sp / 16f) + ScuGeo.hash(i * 11L) * (tw + 16)) % (tw + 26);
                int lx = x + tw + 16 - (int) ph, ly = y + 1 + (int) (ScuGeo.hash(i * 5L) * 8);
                int len = 4 + (int) (ScuGeo.hash(i * 13L) * 10);
                int col = i % 3 == 0 ? 0x70FF4646 : i % 3 == 1 ? 0x7050E6FF : 0x80DDF6FF;
                g.fill(Math.max(x, lx), ly, Math.max(x, Math.min(x + tw + 16, lx + len)), ly + 1, col);
            }
            boolean burst = ScuGeo.hash(frame / 4) < 0.22f;
            int split = burst ? 2 : 1;
            float pulse = 0.5f + 0.5f * Mth.sin(ms / 1000f * 5f);
            int r = (int) Mth.lerp(pulse, 0x7A, 0xB4), gg = (int) Mth.lerp(pulse, 0xD8, 0xF2);
            int blue = 0xFF000000 | (r << 16) | (gg << 8) | 0xFF;
            g.text(font, text, x + 1 - split, y, 0xB0FF3030, false);
            g.text(font, text, x + 1 + split, y, 0xB030E0FF, false);
            g.text(font, text, x + 1, y, blue, false);
        }
    }

    static final class Client implements ClientTooltipComponent {
        final String text;

        Client(String text) { this.text = text; }

        @Override public int getHeight(Font font) { return 12; }

        @Override public int getWidth(Font font) { return font.width(text) + 4; }

        @Override
        public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
            long ms = net.minecraft.util.Util.getMillis();
            long frame = ms / 60;
            float glitchRoll = ScuGeo.hash(frame / 3);
            boolean glitch = glitchRoll < 0.28f;
            String shown = text;
            if (glitch) {
                StringBuilder sb = new StringBuilder(text);
                int swaps = 1 + (int) (ScuGeo.hash(frame * 7) * 3);
                for (int i = 0; i < swaps; i++) {
                    int at = (int) (ScuGeo.hash(frame * 13 + i) * sb.length());
                    if (at < sb.length() && sb.charAt(at) != ' ') sb.setCharAt(at, GLYPHS.charAt((int) (ScuGeo.hash(frame * 29 + i) * GLYPHS.length())));
                }
                shown = sb.toString();
            }
            float t = ms / 1000f;
            int split = glitch ? 2 + (int) (ScuGeo.hash(frame * 3) * 2) : 1;
            int jy = glitch && ScuGeo.hash(frame * 17) < 0.5f ? (ScuGeo.hash(frame * 19) < 0.5f ? -1 : 1) : 0;
            float pulse = 0.5f + 0.5f * Mth.sin(t * 4f);
            int r = (int) Mth.lerp(pulse, 0x2E, 0x7F), gg = (int) Mth.lerp(pulse, 0x9B, 0xD8);
            int blue = 0xFF000000 | (r << 16) | (gg << 8) | 0xFF;
            g.text(font, shown, x + 1 - split, y + jy, 0xA0FF2A2A, false);
            g.text(font, shown, x + 1 + split, y - jy, 0xA02ADCFF, false);
            g.text(font, shown, x + 1, y, blue, false);
            if (glitch && ScuGeo.hash(frame * 23) < 0.4f) {
                int sx = x + (int) (ScuGeo.hash(frame * 31) * Math.max(1, font.width(text)));
                g.fill(sx, y + 3, Math.min(x + font.width(text) + 2, sx + 8), y + 5, 0xC02E9BFF);
            }
        }
    }

    private GlitchNameTooltip() {}
}
