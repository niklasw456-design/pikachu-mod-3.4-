package de.texturemixer.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;

/**
 * Gemeinsame Zeichenhelfer für den Liquid-Glass-Look. Alle Formen werden in der echten Bildschirmauflösung gezeichnet
 * (nicht in dicken GUI-Pixeln) und haben weich auslaufende Kanten, deshalb sehen Rundungen, Ränder und Leuchten sauber
 * und hochauflösend aus. Alles nur mit Rechtecken gezeichnet, unabhängig von Texturen.
 */
final class Fx {
    private Fx() {
    }

    /** Ein GUI-Pixel besteht aus so vielen echten Bildschirmpixeln. */
    private static int scale() {
        return Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static void begin(GuiGraphicsExtractor c, int s) {
        c.pose().pushMatrix();
        c.pose().scale(1f / s, 1f / s);
    }

    private static void end(GuiGraphicsExtractor c) {
        c.pose().popMatrix();
    }

    /** Skaliert die Deckkraft einer ARGB-Farbe. */
    static int alpha(int argb, float f) {
        f = f < 0f ? 0f : Math.min(f, 1f);
        int a = Math.round((argb >>> 24) * f);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static void px(GuiGraphicsExtractor c, int x0, int y0, int x1, int y1, int color) {
        if (x1 <= x0 || y1 <= y0 || (color >>> 24) == 0) return;
        c.fill(x0, y0, x1, y1, color);
    }

    /** Wie weit die Rundung in Zeile d (0 = Kante) nach innen reicht, als Bruchzahl (Kantenglättung). */
    private static float ins(float d, float r) {
        if (r <= 0f || d >= r) return 0f;
        double dy = r - d - 0.5;
        return (float) (r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
    }

    /** Eine Pixelzeile eines gefüllten Rundrechtecks mit weichen Randpixeln. */
    private static void span(GuiGraphicsExtractor c, int x, int ry, int w, float in, int color) {
        int fl = (int) Math.floor(in);
        float cov = 1f - (in - fl);
        px(c, x + fl + 1, ry, x + w - fl - 1, ry + 1, color);
        int ac = alpha(color, cov);
        px(c, x + fl, ry, x + fl + 1, ry + 1, ac);
        px(c, x + w - fl - 1, ry, x + w - fl, ry + 1, ac);
    }

    /** Gefülltes Rundrechteck in Bildschirmpixeln. */
    private static void hiRound(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color,
                                boolean top, boolean bottom) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r < 2) {
            px(c, x, y, x + w, y + h, color);
            return;
        }
        int rt = top ? r : 0;
        int rb = bottom ? r : 0;
        for (int d = 0; d < rt; d++) span(c, x, y + d, w, ins(d, r), color);
        px(c, x, y + rt, x + w, y + h - rb, color);
        for (int d = 0; d < rb; d++) span(c, x, y + h - 1 - d, w, ins(d, r), color);
    }

    /** Gefülltes Rechteck mit runden Ecken (oben und/oder unten), GUI-Koordinaten. */
    static void roundRect(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color,
                          boolean top, boolean bottom) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int s = scale();
        begin(c, s);
        hiRound(c, x * s, y * s, w * s, h * s, Math.round(r * s * 1.3f), color, top, bottom);
        end(c);
    }

    static void roundRect(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color) {
        roundRect(c, x, y, w, h, r, color, true, true);
    }

    /** Fläche mit hauchdünnem Rand und runden Ecken; Füllung und Rand dürfen durchsichtig sein. */
    static void panel(GuiGraphicsExtractor c, int x, int y, int w, int h, int fill, int border, int r) {
        if (w <= 0 || h <= 0) return;
        int s = scale();
        begin(c, s);
        hiPanel(c, x * s, y * s, w * s, h * s, Math.round(r * s * 1.3f), fill, border, s);
        end(c);
    }

    private static void hiPanel(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int fill, int border, int s) {
        int bt = Math.max(1, Math.round(s * 0.5f));
        boolean hasB = (border >>> 24) != 0;
        boolean hasF = (fill >>> 24) != 0;
        int bcol = hasB ? border : fill;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r < 2) {
            px(c, x + bt, y + bt, x + w - bt, y + h - bt, fill);
            px(c, x, y, x + w, y + bt, bcol);
            px(c, x, y + h - bt, x + w, y + h, bcol);
            px(c, x, y + bt, x + bt, y + h - bt, bcol);
            px(c, x + w - bt, y + bt, x + w, y + h - bt, bcol);
            return;
        }
        int ri = Math.max(0, r - bt);
        for (int d = 0; d < r; d++) {
            float o = ins(d, r);
            for (int k = 0; k < 2; k++) {
                int ry = k == 0 ? y + d : y + h - 1 - d;
                if (d < bt) {
                    span(c, x, ry, w, o, bcol);
                    continue;
                }
                float in = bt + ins(d - bt, ri);
                int ol = (int) Math.floor(o);
                float cov = 1f - (o - ol);
                int il = Math.max(ol + 1, (int) Math.ceil(in));
                px(c, x + ol + 1, ry, x + il, ry + 1, bcol);
                px(c, x + w - il, ry, x + w - ol - 1, ry + 1, bcol);
                int ac = alpha(bcol, cov);
                px(c, x + ol, ry, x + ol + 1, ry + 1, ac);
                px(c, x + w - ol - 1, ry, x + w - ol, ry + 1, ac);
                if (w - 2 * il > 0) px(c, x + il, ry, x + w - il, ry + 1, fill);
            }
        }
        px(c, x, y + r, x + bt, y + h - r, bcol);
        px(c, x + w - bt, y + r, x + w, y + h - r, bcol);
        px(c, x + bt, y + r, x + w - bt, y + h - r, fill);
        gloss(c, x, y, w, h, r, fill, s);
    }

    /** Flüssiges Glas: heller Schimmer oben, feine Lichtkante, leichter Schatten am unteren Rand. */
    private static void gloss(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int fill, int s) {
        int fa = fill >>> 24;
        if (fa < 10 || fa >= 0xFA || w < 14 * s || h < 12 * s) return;
        float f = clamp01((fa - 8) / 110f);
        int x0 = x + r, x1 = x + w - r;
        if (x1 - x0 < 4) return;
        int band = Math.min(h / 2, 12 * s);
        int bt = Math.max(1, Math.round(s * 0.5f));
        c.fillGradient(x0, y + bt, x1, y + bt + band, alpha(Theme.glassTop(), f), 0x00FFFFFF);
        px(c, x0, y + bt, x1, y + bt + Math.max(1, s / 2), alpha(Theme.glassEdge(), f));
        int lo = Math.min(h / 3, 6 * s);
        c.fillGradient(x0, y + h - bt - lo, x1, y + h - bt, 0x00000000, alpha(0x16000000, f));
    }

    /** Hauchdünner Rahmen ohne Füllung (Auswahl, Fokus), GUI-Koordinaten. */
    static void outline(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int s = scale();
        begin(c, s);
        hiPanel(c, x * s, y * s, w * s, h * s, Math.round(r * s * 1.3f), 0, color, s);
        end(c);
    }

    /** Gefülltes Rechteck mit Bruchzahl-Koordinaten (zum Beispiel für halb so dünne Linien). */
    static void rectF(GuiGraphicsExtractor c, float x, float y, float w, float h, int color) {
        if ((color >>> 24) == 0 || w <= 0f || h <= 0f) return;
        int s = scale();
        begin(c, s);
        int x0 = Math.round(x * s), y0 = Math.round(y * s);
        px(c, x0, y0, Math.max(x0 + 1, Math.round((x + w) * s)), Math.max(y0 + 1, Math.round((y + h) * s)), color);
        end(c);
    }

    /** Weicher Leuchtrand um eine Fläche (mehrere durchsichtige runde Schichten). */
    static void glow(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color, float strength) {
        if (strength <= 0.01f) return;
        for (int i = 7; i >= 1; i--) {
            int e = i * 2;
            roundRect(c, x - e, y - e, w + 2 * e, h + 2 * e, r + e, alpha(color, 0.045f * strength));
        }
    }

    /**
     * Großes Glasfenster: weicher Schatten, Glaskörper, heller Lichtverlauf oben. a = Deckkraft (0..1).
     */
    static void window(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, float a) {
        a = clamp01(a);
        if (a <= 0.01f) return;
        float dk = Theme.blend();
        for (int i = 1; i <= 8; i++) {
            float k = 1f - i / 9f;
            roundRect(c, x - i, y - i + 4, w + 2 * i, h + 2 * i, r + i, alpha(0xFF000000, (0.045f + 0.03f * dk) * k * a));
        }
        panel(c, x, y, w, h, alpha(Theme.bg(), a), alpha(Theme.border(), a), r);
        int top = Math.min(h / 2, 90);
        c.fillGradient(x + 3, y + r + 2, x + w - 3, y + r + 2 + top, alpha(Theme.glassTop(), a * 0.6f), 0x00FFFFFF);
    }

    static float clamp01(float t) {
        return t < 0f ? 0f : Math.min(t, 1f);
    }

    static float easeOut(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }
}
