package com.musicdj;

import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** Drawing helpers shared by the MusicDJ canvases (MIDP 2.0 Graphics primitives + PNG icons). */
public class UIDraw {
    public static final int C_BG          = 0x0b0a0e;
    public static final int C_LANE        = 0x17141c;
    public static final int C_LANE_EDGE   = 0x2a2632;
    public static final int C_LANE_SHADOW = 0x08070a;
    public static final int C_DOT         = 0x4b4654;
    public static final int C_TITLE_BG    = 0x4a0909;
    public static final int C_TITLE_LINE  = 0x8a1e1e;
    public static final int C_TITLE_TEXT  = 0xf6e8d0;
    public static final int C_TEMPO_TEXT  = 0xe8d2b8;
    public static final int C_TEXT        = 0xded2c4;
    public static final int C_TEXT_DIM    = 0xb8a79a;
    public static final int C_WHITE       = 0xffffff;

    /** Category base colours shared with the Intro/Verse/Chorus/Break tabs and bubbles. */
    public static final int[] CAT_BASE = {0x4a8b44, 0x366fa4, 0xbe6c2c, 0x8d3e91};

    private static Font fSmall;
    private static Font fSmallBold;
    private static Font fMed;
    private static Font fMedBold;

    private static Image[][] icons = new Image[4][2]; // [instrument][0=32px,1=16px]
    private static boolean iconsLoaded = false;

    public static Font small() {
        if (fSmall == null) fSmall = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_SMALL);
        return fSmall;
    }

    public static Font smallBold() {
        if (fSmallBold == null) fSmallBold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);
        return fSmallBold;
    }

    public static Font med() {
        if (fMed == null) fMed = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_PLAIN, Font.SIZE_MEDIUM);
        return fMed;
    }

    public static Font medBold() {
        if (fMedBold == null) fMedBold = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM);
        return fMedBold;
    }

    public static int clamp(int v, int lo, int hi) {
        if (v < lo) return lo;
        if (v > hi) return hi;
        return v;
    }

    public static int mixColor(int c1, int c2, int num, int den) {
        if (den <= 0) return c1;
        int r1 = (c1 >> 16) & 0xff, g1 = (c1 >> 8) & 0xff, b1 = c1 & 0xff;
        int r2 = (c2 >> 16) & 0xff, g2 = (c2 >> 8) & 0xff, b2 = c2 & 0xff;
        int r = r1 + (r2 - r1) * num / den;
        int g = g1 + (g2 - g1) * num / den;
        int b = b1 + (b2 - b1) * num / den;
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------- compact title bar
    /** Height of the compact, flat (no gradient/shading) custom title bar. */
    public static int compactTitleHeight(int w) {
        int th = w * 22 / 176;
        if (th < 18) th = 18;
        if (th > 28) th = 28;
        return th;
    }

    /**
     * Compact flat title bar: "MusicDJ(TM)" plus right-aligned info (tempo, bar name).
     * No gradient shading, no status icons. Native softkey hints are drawn by the phone below the Canvas.
     */
    public static void drawCompactTitleBar(Graphics g, int w, int th, String title, boolean tm,
                                           String rightText, int rightColor) {
        // flat background + thin bottom separator
        g.setColor(C_TITLE_BG);
        g.fillRect(0, 0, w, th);
        g.setColor(C_TITLE_LINE);
        g.fillRect(0, th - 1, w, 1);

        String t = title == null ? "" : title;
        Font rf = smallBold();
        int rightW = (rightText != null && rightText.length() > 0) ? rf.stringWidth(rightText) : 0;
        int rightLimit = (rightW > 0) ? (w - 4 - rightW - 4) : (w - 4);

        Font tf = (medBold().getHeight() + 5 <= th) ? medBold() : smallBold();
        if (tf.stringWidth(t) > rightLimit - 4 && tf != smallBold()) tf = smallBold();

        int tw = tf.stringWidth(t);
        int tmW = tm ? smallBold().stringWidth("TM") : 0;
        boolean useTm = tm;
        if (tw + tmW + 2 > rightLimit - 4) useTm = false;
        if (tw > rightLimit - 4 && rightW > 0) {
            // not enough room for both: drop right text, keep title
            rightText = null;
            rightW = 0;
            rightLimit = w - 4;
            if (tm && tw + tmW + 2 <= rightLimit - 4) useTm = true;
        }
        int totalW = tw + (useTm ? tmW + 2 : 0);
        int startX;
        if (w >= 160) startX = (w - totalW) / 2;
        else startX = 4;
        if (rightW > 0 && startX + totalW > rightLimit) startX = 4;
        if (startX + totalW > (rightW > 0 ? rightLimit : w - 4)) {
            startX = (rightW > 0 ? rightLimit : w - 4) - totalW;
        }
        if (startX < 2) startX = 2;

        int ty = (th - tf.getHeight()) / 2;
        g.setFont(tf);
        g.setColor(C_TITLE_TEXT);
        g.drawString(t, startX, ty, Graphics.TOP | Graphics.LEFT);
        if (useTm) {
            int tmy = ty + (tf.getHeight() - smallBold().getHeight()) / 2 - 1;
            if (tmy < 0) tmy = 0;
            g.setFont(smallBold());
            g.setColor(C_TITLE_TEXT);
            g.drawString("TM", startX + tw + 2, tmy, Graphics.TOP | Graphics.LEFT);
        }
        if (rightText != null && rightText.length() > 0) {
            drawTextRight(g, rightText, w - 4, th / 2, rf, rightColor);
        }
    }

    // ------------------------------------------------------------- text helpers
    public static void fillCircle(Graphics g, int color, int x, int y, int d) {
        if (d <= 0) return;
        g.setColor(color);
        g.fillArc(x, y, d, d, 0, 360);
    }

    public static void drawCentered(Graphics g, String s, int cx, int cy, Font f, int color) {
        if (s == null) return;
        int tw = f.stringWidth(s);
        int th = f.getHeight();
        g.setFont(f);
        g.setColor(color);
        g.drawString(s, cx - tw / 2, cy - th / 2, Graphics.TOP | Graphics.LEFT);
    }

    public static void drawText(Graphics g, String s, int x, int cy, Font f, int color) {
        if (s == null) return;
        g.setFont(f);
        g.setColor(color);
        g.drawString(s, x, cy - f.getHeight() / 2, Graphics.TOP | Graphics.LEFT);
    }

    public static void drawTextRight(Graphics g, String s, int rightX, int cy, Font f, int color) {
        if (s == null) return;
        int tw = f.stringWidth(s);
        g.setFont(f);
        g.setColor(color);
        g.drawString(s, rightX - tw, cy - f.getHeight() / 2, Graphics.TOP | Graphics.LEFT);
    }

    // ------------------------------------------------------------- widgets
    /** Category (0 Intro, 1 Verse, 2 Chorus, 3 Break) for a block number 1..32. */
    public static int categoryOfBlock(int number) {
        if (number < 1) return 0;
        int c = (number - 1) / 8;
        if (c < 0) return 0;
        if (c > 3) return 3;
        return c;
    }

    /**
     * Bar-number strip: rounded on the left (next to the instrument-icon column) and square/flush
     * on the right, attached to the screen edge (no right rounding).
     */
    public static void drawPill(Graphics g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        int r = h / 2;
        // outer shape: left semicircle + rectangle up to the right screen edge
        g.setColor(0x3d415c);
        g.fillArc(x, y, h, h, 90, 180);
        g.fillRect(x + r, y, w - r, h);
        // inner body: 1px outline top/bottom/left, no border on the right edge
        g.setColor(0x9da1c0);
        if (h > 2) g.fillArc(x + 1, y + 1, h - 2, h - 2, 90, 180);
        g.fillRect(x + r, y + 1, w - r, h - 2);
        // glossy top highlight, flush right
        int hh = h / 2;
        if (hh > 1) {
            g.setColor(0xc9cde4);
            g.fillRect(x + r, y + 1, w - r, hh - 1);
            if (h > 4) g.fillArc(x + 1, y + 1, h - 2, h - 2, 90, 90);
        }
    }

    /**
     * Glossy numbered bubble whose colour matches its category:
     * Intro = green, Verse = blue, Chorus = orange, Break = purple (same bases as PickerCanvas tabs).
     * Selected bubbles keep their category colour and get a bright outer ring (+ triangle/halo on canvas).
     */
    public static void drawBubble(Graphics g, int cx, int cy, int d, boolean selected, int number) {
        if (d < 6) d = 6;
        int x0 = cx - d / 2;
        int y0 = cy - d / 2;
        int base = CAT_BASE[categoryOfBlock(number)];
        int outline = mixColor(base, 0x000000, 58, 100);
        int rim = mixColor(base, 0x000000, 34, 100);
        int highlight = mixColor(base, 0xffffff, selected ? 68 : 54, 100);
        int txt = mixColor(base, 0x000000, 82, 100);

        if (selected) {
            fillCircle(g, 0xfff0b0, x0 - 1, y0 - 1, d + 2);
        }
        fillCircle(g, outline, x0, y0, d);
        fillCircle(g, base, x0 + 1, y0 + 1, d - 2);
        g.setColor(rim);
        g.drawArc(x0 + 1, y0 + 1, d - 2, d - 2, 275, 80);
        int hd = d / 2;
        fillCircle(g, highlight, x0 + (d / 5), y0 + (d / 10), hd);
        fillCircle(g, base, x0 + (d / 4) + 1, y0 + (d / 6) + 1, hd - 2);

        String s = "" + number;
        Font f = smallBold();
        if (f.stringWidth(s) > d - 2) f = small();
        drawCentered(g, s, cx, cy, f, txt);
    }

    /** Red bubble used by the Clear Cell preview ("cells to be cleared are red"). */
    public static void drawDangerBubble(Graphics g, int cx, int cy, int d, int number) {
        if (d < 6) d = 6;
        int x0 = cx - d / 2;
        int y0 = cy - d / 2;
        int outline = 0x560a0a;
        int base = 0xd63a2f;
        int highlight = 0xff9c8c;
        int rim = 0x7a140e;
        int txt = 0xffffff;
        fillCircle(g, outline, x0, y0, d);
        fillCircle(g, base, x0 + 1, y0 + 1, d - 2);
        g.setColor(rim);
        g.drawArc(x0 + 1, y0 + 1, d - 2, d - 2, 275, 80);
        int hd = d / 2;
        fillCircle(g, highlight, x0 + (d / 5), y0 + (d / 10), hd);
        fillCircle(g, base, x0 + (d / 4) + 1, y0 + (d / 6) + 1, hd - 2);

        String s = "" + number;
        Font f = smallBold();
        if (f.stringWidth(s) > d - 2) f = small();
        drawCentered(g, s, cx, cy, f, txt);
    }

    /** Edge arrow for the Duplicate Bar "before / after" indicator. */
    public static void drawEdgeArrow(Graphics g, int x, int cy, boolean right, int size) {
        if (size < 3) size = 3;
        int len = size * 2;
        if (right) {
            g.setColor(0x1c1212);
            g.fillTriangle(x + len + 1, cy + 1, x + 1, cy - size + 1, x + 1, cy + size + 1);
            g.setColor(0xffd27a);
            g.fillTriangle(x + len, cy, x, cy - size, x, cy + size);
        } else {
            g.setColor(0x1c1212);
            g.fillTriangle(x - len - 1, cy + 1, x + 1, cy - size + 1, x + 1, cy + size + 1);
            g.setColor(0xffd27a);
            g.fillTriangle(x - len, cy, x, cy - size, x, cy + size);
        }
    }

    /** Downward arrow centered on the column for Paste Bar -> Here (paste into selected column). */
    public static void drawHereArrow(Graphics g, int cx, int cy, int size) {
        if (size < 3) size = 3;
        g.setColor(0x1c1212);
        g.fillTriangle(cx + 1, cy + size + 1, cx - size + 1, cy - size + 1, cx + size + 1, cy - size + 1);
        g.setColor(0xffd27a);
        g.fillTriangle(cx, cy + size, cx - size, cy - size, cx + size, cy - size);
    }

    /** White upward-pointing cursor triangle below the selected bubble. */
    public static void drawCursorTriangle(Graphics g, int cx, int topY, int size) {
        if (size < 3) size = 3;
        int h = size + size / 2;
        g.setColor(0x1c1212);
        g.fillTriangle(cx + 1, topY + 1, cx - size + 1, topY + h + 1, cx + size + 1, topY + h + 1);
        g.setColor(0xf8f6f0);
        g.fillTriangle(cx, topY, cx - size, topY + h, cx + size, topY + h);
    }

    // ------------------------------------------------------------- instrument icons
    public static void loadIcons() {
        if (iconsLoaded) return;
        iconsLoaded = true;
        String[] names = {"drums", "bass", "piano", "trumpet"};
        int[] sizes = {32, 16};
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 2; j++) {
                // Only two supplied variants are used: 32x32 base BMP icons and the
                // hand-drawn 16x16 *_16.bmp variations (no 24px intermediate size).
                String path = "/res/ic_" + names[i] + sizes[j] + ".png";
                try {
                    icons[i][j] = Image.createImage(path);
                } catch (Throwable t) {
                    icons[i][j] = null;
                }
            }
        }
    }

    /**
     * Draws one of the supplied instrument icons (drums/bass/piano/trumpet): the 32px base
     * icon when the box is at least 32px, otherwise the hand-drawn 16px variation.
     * (No 24px intermediate variants are used.)
     */
    public static void drawInstrumentIcon(Graphics g, int inst, int x, int y, int w, int h) {
        if (inst < 0 || inst > 3 || w <= 0 || h <= 0) return;
        if (!iconsLoaded) loadIcons();
        int avail = w < h ? w : h;
        int idx;
        if (avail >= 32) idx = 0;       // 32x32 icons
        else if (avail >= 12) idx = 1;  // hand-drawn 16x16 variation
        else return;
        Image img = icons[inst][idx];
        if (img == null) return;
        int iw = img.getWidth();
        int ih = img.getHeight();
        g.drawImage(img, x + (w - iw) / 2, y + (h - ih) / 2, Graphics.TOP | Graphics.LEFT);
    }
}
