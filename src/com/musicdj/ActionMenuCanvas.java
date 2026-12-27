package com.musicdj;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * Action submenu opened by # (Bars) or * (Blocks), or from Menu -> Bars... / Blocks....
 * Items are numbered 1..N; pressing a digit instantly opens that action, 0 cancels.
 * Left softkey Select / center confirms the highlighted row; right softkey Cancel.
 * No footer hint is drawn; the list scrolls when there are more items than fit.
 */
public class ActionMenuCanvas extends Canvas {
    public static final int MENU_BARS = 0;
    public static final int MENU_BLOCKS = 1;

    private MusicDJMidlet midlet;
    private String titleText = "";
    private String[] items = new String[0];
    private int kind = MENU_BARS;
    private int selected = 0;
    private int scroll = 0;

    private int w, h, titleH, listTop, rowH, visibleRows;

    private int lastTapRow = -1;
    private long lastTapTime = 0;

    public ActionMenuCanvas(MusicDJMidlet midlet) {
        super();
        this.midlet = midlet;
    }

    public void open(String title, String[] items, int kind) {
        this.titleText = title == null ? "" : title;
        this.items = items == null ? new String[0] : items;
        this.kind = kind;
        this.selected = 0;
        this.scroll = 0;
        this.lastTapRow = -1;
        this.lastTapTime = 0;
        computeMetrics();
        ensureSelectedVisible();
        repaint();
    }

    public int getSelectedIndex() {
        return selected;
    }

    public int getKind() {
        return kind;
    }

    private Font rowFont() {
        return (w >= 170) ? UIDraw.medBold() : UIDraw.smallBold();
    }

    private void computeMetrics() {
        w = getWidth();
        h = getHeight();
        if (w <= 0) w = 176;
        if (h <= 0) h = 220;
        titleH = UIDraw.compactTitleHeight(w);
        Font rf = rowFont();
        int fh = rf.getHeight();
        rowH = fh + 11;
        if (rowH < 20) rowH = 20;
        listTop = titleH + 8;
        int listH = h - listTop - 4;
        if (listH < 16) {
            listH = 16;
        }
        int count = items.length < 1 ? 1 : items.length;
        if (listH / rowH < count) {
            rowH = fh + 5;
            if (rowH < 18) rowH = 18;
        }
        visibleRows = listH / rowH;
        if (visibleRows < 1) visibleRows = 1;
        if (items.length > 0 && visibleRows > items.length) visibleRows = items.length;
    }

    private void ensureSelectedVisible() {
        if (items.length == 0) {
            selected = 0;
            scroll = 0;
            return;
        }
        if (selected < 0) selected = 0;
        if (selected >= items.length) selected = items.length - 1;
        if (visibleRows < 1) visibleRows = 1;
        if (selected < scroll) scroll = selected;
        if (selected >= scroll + visibleRows) scroll = selected - visibleRows + 1;
        int maxScroll = items.length - visibleRows;
        if (maxScroll < 0) maxScroll = 0;
        if (scroll > maxScroll) scroll = maxScroll;
        if (scroll < 0) scroll = 0;
    }

    private void move(int delta) {
        if (items.length == 0) return;
        selected = (selected + delta + items.length) % items.length;
        ensureSelectedVisible();
        repaint();
    }

    protected void sizeChanged(int nw, int nh) {
        computeMetrics();
        ensureSelectedVisible();
        repaint();
    }

    protected void paint(Graphics g) {
        computeMetrics();
        ensureSelectedVisible();
        g.setColor(UIDraw.C_BG);
        g.fillRect(0, 0, w, h);

        UIDraw.drawCompactTitleBar(g, w, titleH, titleText, false, null, UIDraw.C_TEMPO_TEXT);

        Font rf = rowFont();
        int numW = rf.stringWidth("0") * 2 + 8;
        for (int row = 0; row < visibleRows; row++) {
            int idx = scroll + row;
            if (idx >= items.length) break;
            int y = listTop + row * rowH;
            boolean sel = (idx == selected);
            if (sel) {
                g.setColor(0x263a63);
                g.fillRect(4, y + 1, w - 8, rowH - 2);
                g.setColor(0xffd27a);
                g.fillRect(4, y + 1, 3, rowH - 2);
            }
            int cy = y + rowH / 2;
            int tx = 12;
            UIDraw.drawText(g, "" + (idx + 1), tx, cy, rf, sel ? 0xffffff : 0xffd27a);
            UIDraw.drawText(g, items[idx], tx + numW, cy, rf, sel ? 0xffffff : 0xf0e6d8);
        }
    }

    protected void keyPressed(int keyCode) {
        if (keyCode >= Canvas.KEY_NUM0 && keyCode <= Canvas.KEY_NUM9) {
            int d = keyCode - Canvas.KEY_NUM0;
            if (d == 0) {
                midlet.actionMenuChoose(-1);
            } else if (d <= items.length) {
                // digits in shortcut menus instantly open the action
                midlet.actionMenuChoose(d - 1);
            }
            return;
        }
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) {
            move(-1);
        } else if (act == Canvas.DOWN) {
            move(1);
        } else if (act == Canvas.FIRE) {
            midlet.actionMenuChoose(selected);
        } else if (keyCode == -8 || keyCode == 127) {
            midlet.actionMenuChoose(-1);
        }
    }

    protected void keyRepeated(int keyCode) {
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) move(-1);
        else if (act == Canvas.DOWN) move(1);
    }

    protected void pointerPressed(int x, int y) {
        computeMetrics();
        if (y < listTop || items.length == 0) return;
        int row = (y - listTop) / rowH;
        if (row < 0 || row >= visibleRows) return;
        int idx = scroll + row;
        if (idx < 0 || idx >= items.length) return;
        long now = System.currentTimeMillis();
        if (idx == selected && idx == lastTapRow && now - lastTapTime < 700L) {
            lastTapTime = 0;
            midlet.actionMenuChoose(idx);
            return;
        }
        selected = idx;
        lastTapRow = idx;
        lastTapTime = now;
        repaint();
    }
}
