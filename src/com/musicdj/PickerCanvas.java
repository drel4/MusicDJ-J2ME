package com.musicdj;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * MusicDJ block picker (TrackLibPage): Intro / Verse / Chorus / Break tabs + 8 blocks.
 * Native softkey hints are supplied by Commands ("Insert" / "Back").
 *
 * Keys: 1-4 pick category directly; Up from top block row focuses tabs;
 * on tabs Left/Right switches category, Down/Fire returns to blocks.
 */
public class PickerCanvas extends Canvas {
    private static final String[] SHORT_CAT_NAMES = {"Int", "Ver", "Cho", "Brk"};
    private MusicDJMidlet midlet;
    private int inst, col;
    private int category = 0;
    private int sel = 0;        // 0..7 inside category
    private int focus = 1;      // 0 = tabs, 1 = blocks
    private int existingBlock = 0;

    private int w, h, topH;
    private int tabX, tabY, tabW, tabH, tabGap;
    private int cols, rows;
    private int tileW, tileH, gapX, gapY;
    private int gridX, gridY;
    private int bubbleD;
    private int footerH;

    private long lastTapTime = 0;
    private int lastTapIdx = -1;

    public PickerCanvas(MusicDJMidlet midlet) {
        super();
        this.midlet = midlet;
    }

    public void open(int inst, int col, int currentBlockId) {
        this.inst = inst;
        this.col = col;
        this.existingBlock = currentBlockId;
        if (currentBlockId >= 1 && currentBlockId <= 32) {
            category = (currentBlockId - 1) / 8;
            sel = (currentBlockId - 1) % 8;
        } else {
            category = 0;
            sel = 0;
        }
        focus = 1;
        lastTapIdx = -1;
        lastTapTime = 0;
        computeMetrics();
        repaint();
    }

    public int getInst() {
        return inst;
    }

    public int getCol() {
        return col;
    }

    public int getBlockId() {
        return category * 8 + sel + 1;
    }

    public void confirmInsert() {
        midlet.insertPickedBlock(inst, col, getBlockId());
    }

    private void computeMetrics() {
        w = getWidth();
        h = getHeight();
        if (w <= 0) w = 176;
        if (h <= 0) h = 220;
        topH = UIDraw.compactTitleHeight(w);
        footerH = 0;

        tabGap = 2;
        tabX = 2;
        tabY = topH + 3;
        tabH = UIDraw.clamp(w * 26 / 176, 15, 30);
        tabW = (w - tabX * 2 - tabGap * 3) / 4;

        cols = 4;
        rows = 2;
        if (w < 112) {
            cols = 2;
            rows = 4;
        }
        gapX = w / 40 + 2;
        gapY = 4;
        int gridTop = tabY + tabH + 4;
        int availH = h - gridTop - 2;
        if (availH < 20) availH = 20;
        tileW = (w - 4 - gapX * (cols - 1)) / cols;
        int maxTileH = tileW * 3 / 2;
        if (maxTileH < 20) maxTileH = 20;
        tileH = (availH - gapY * (rows - 1)) / rows;
        if (tileH > maxTileH) tileH = maxTileH;
        if (tileH < 14) tileH = 14;
        int gridH = rows * tileH + (rows - 1) * gapY;
        int extra = availH - gridH;
        if (extra < 0) extra = 0;
        gridX = (w - (cols * tileW + (cols - 1) * gapX)) / 2;
        gridY = gridTop + extra / 3;

        bubbleD = tileW - 6;
        if (bubbleD > tileH - 4) bubbleD = tileH - 4;
        if (bubbleD > w * 20 / 100) bubbleD = w * 20 / 100;
        if (bubbleD > 44) bubbleD = 44;
        if (bubbleD < 11) bubbleD = 11;
    }

    private int bubbleCX(int idx) {
        int c = idx % cols;
        return gridX + c * (tileW + gapX) + tileW / 2;
    }

    private int bubbleCY(int idx) {
        int r = idx / cols;
        return gridY + r * (tileH + gapY) + tileH / 2;
    }

    private void selectCategory(int c) {
        c = (c + 4) % 4;
        if (c != category) {
            category = c;
            // keep sel in 0..7
        }
        repaint();
    }

    private void selectBlock(int c, int s, boolean preview) {
        category = (c + 4) % 4;
        sel = UIDraw.clamp(s, 0, 7);
        if (preview) midlet.previewBlock(inst, getBlockId());
        repaint();
    }

    protected void sizeChanged(int nw, int nh) {
        computeMetrics();
        repaint();
    }

    protected void paint(Graphics g) {
        computeMetrics();
        w = getWidth();
        h = getHeight();

        g.setColor(UIDraw.C_BG);
        g.fillRect(0, 0, w, h);

        String instName = MusicDJMidlet.INST_NAMES[inst];
        String sub = (w >= 210) ? (instName + " Bar " + (col + 1)) : ("Bar " + (col + 1));
        UIDraw.drawCompactTitleBar(g, w, topH, "Select Cell", false, sub, UIDraw.C_TEMPO_TEXT);

        // category tabs
        int[] catColors = UIDraw.CAT_BASE;
        Font tf = UIDraw.smallBold();
        for (int i = 0; i < 4; i++) {
            int x = tabX + i * (tabW + tabGap);
            boolean active = (i == category);
            if (active) {
                int base = catColors[i];
                g.setColor(UIDraw.mixColor(base, 0x000000, 1, 3));
                g.fillRoundRect(x, tabY, tabW, tabH, 6, 6);
                g.setColor(base);
                g.fillRoundRect(x + 1, tabY + 1, tabW - 2, tabH - 3, 5, 5);
                g.setColor(UIDraw.mixColor(base, 0xffffff, 1, 3));
                g.fillRoundRect(x + 2, tabY + 2, tabW - 4, tabH / 3, 4, 4);
                if (focus == 0) {
                    g.setColor(0xffffff);
                    g.drawRoundRect(x, tabY, tabW - 1, tabH - 1, 6, 6);
                    g.drawRoundRect(x + 1, tabY + 1, tabW - 3, tabH - 3, 5, 5);
                }
            } else {
                g.setColor(0x1c171f);
                g.fillRoundRect(x, tabY, tabW, tabH, 6, 6);
                g.setColor(0x3d3444);
                g.drawRoundRect(x, tabY, tabW - 1, tabH - 1, 6, 6);
            }
            String nm = MusicDJMidlet.CAT_NAMES[i];
            Font use = tf;
            if (use.stringWidth(nm) > tabW - 4) {
                use = UIDraw.small();
                if (use.stringWidth(nm) > tabW - 4) nm = SHORT_CAT_NAMES[i];
            }
            UIDraw.drawCentered(g, nm, x + tabW / 2, tabY + tabH / 2, use,
                    active ? 0xffffff : 0xa89890);
        }

        // blocks
        for (int i = 0; i < 8; i++) {
            int cx = bubbleCX(i);
            int cy = bubbleCY(i);
            int blockId = category * 8 + i + 1;
            boolean isSel = (i == sel);
            if (isSel) {
                // selection halo
                int hd = bubbleD + 6;
                g.setColor(focus == 1 ? 0xffe6a0 : 0x8a7a60);
                g.drawArc(cx - hd / 2, cy - hd / 2, hd, hd, 0, 360);
            }
            UIDraw.drawBubble(g, cx, cy, bubbleD, isSel, blockId);
            if (isSel && focus == 1) {
                int tw = bubbleD / 3;
                if (tw < 3) tw = 3;
                if (tw > 5) tw = 5;
                int th = tw + tw / 2;
                UIDraw.drawCursorTriangle(g, cx, cy + bubbleD / 2 + 2, tw);
            }
            if (blockId == existingBlock) {
                // marker for the block currently assigned to the cell
                g.setColor(0xffffff);
                int dx = cx + bubbleD / 2 - 3;
                int dy = cy - bubbleD / 2 + 1;
                g.fillRect(dx, dy, 3, 3);
            }
        }

        // info text under the grid (native softkeys show Insert / Back; no on-canvas key hints)
        int gridBottom = gridY + rows * tileH + (rows - 1) * gapY;
        int infoY = gridBottom + 5;
        int infoFontH = UIDraw.small().getHeight();
        if (infoY + infoFontH <= h - 2) {
            int blockId = getBlockId();
            String l1 = "Cell " + blockId + " - " + MusicDJMidlet.CAT_NAMES[category];
            LoopBank bank = midlet.getBanks()[inst];
            String l2 = "";
            if (bank != null) {
                l2 = bank.blockUsed[blockId - 1] + ((bank.blockUsed[blockId - 1] == 1) ? " layer, " : " layers, ") +
                        bank.noteCount(blockId) + " notes";
            }
            UIDraw.drawCentered(g, l1, w / 2, infoY + infoFontH / 2, UIDraw.smallBold(), 0xf6e8d0);
            if (infoY + infoFontH * 2 + 2 <= h - 2) {
                UIDraw.drawCentered(g, l2, w / 2, infoY + infoFontH + infoFontH / 2,
                        UIDraw.small(), 0xbca99c);
            }
        }
    }

    protected void keyPressed(int keyCode) {
        int act = getGameAction(keyCode);
        if (keyCode >= Canvas.KEY_NUM1 && keyCode <= Canvas.KEY_NUM4) {
            int c = keyCode - Canvas.KEY_NUM1;
            category = c;
            focus = 0;
            repaint();
            return;
        }
        if (keyCode == Canvas.KEY_STAR) {
            midlet.previewBlock(inst, getBlockId());
            return;
        }
        if (keyCode == -8 || keyCode == 127) { // clear key
            midlet.clearCellAndReturn(inst, col);
            return;
        }
        if (focus == 0) {
            if (act == Canvas.LEFT) {
                selectCategory(category - 1);
            } else if (act == Canvas.RIGHT) {
                selectCategory(category + 1);
            } else if (act == Canvas.DOWN || act == Canvas.FIRE) {
                focus = 1;
                midlet.previewBlock(inst, getBlockId());
                repaint();
            } else if (keyCode == Canvas.KEY_NUM0) {
                // no-op
            }
        } else {
            if (act == Canvas.LEFT) {
                if (sel == 0) selectBlock(category - 1, 7, true);
                else selectBlock(category, sel - 1, true);
            } else if (act == Canvas.RIGHT) {
                if (sel == 7) selectBlock(category + 1, 0, true);
                else selectBlock(category, sel + 1, true);
            } else if (act == Canvas.UP) {
                if (sel < cols) {
                    focus = 0;
                    repaint();
                } else {
                    selectBlock(category, sel - cols, true);
                }
            } else if (act == Canvas.DOWN) {
                if (sel + cols < 8) selectBlock(category, sel + cols, true);
            } else if (act == Canvas.FIRE) {
                confirmInsert();
            }
        }
    }

    protected void keyRepeated(int keyCode) {
        int act = getGameAction(keyCode);
        if (focus == 0) {
            if (act == Canvas.LEFT) selectCategory(category - 1);
            else if (act == Canvas.RIGHT) selectCategory(category + 1);
        } else {
            if (act == Canvas.LEFT) {
                if (sel == 0) selectBlock(category - 1, 7, false);
                else selectBlock(category, sel - 1, false);
            } else if (act == Canvas.RIGHT) {
                if (sel == 7) selectBlock(category + 1, 0, false);
                else selectBlock(category, sel + 1, false);
            }
        }
    }

    protected void pointerPressed(int x, int y) {
        // tabs
        if (y >= tabY && y < tabY + tabH + 2) {
            int i = (x - tabX) / (tabW + tabGap);
            if (i >= 0 && i < 4 && x >= tabX) {
                int ix = x - tabX - i * (tabW + tabGap);
                if (ix <= tabW) {
                    category = i;
                    focus = 0;
                    lastTapIdx = -1;
                    repaint();
                }
            }
            return;
        }
        // blocks
        int idx = -1;
        for (int i = 0; i < 8; i++) {
            int cx = bubbleCX(i);
            int cy = bubbleCY(i);
            int r = bubbleD / 2 + 4;
            int dx = x - cx, dy = y - cy;
            if (dx * dx + dy * dy <= r * r) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            int c = (x - gridX) / (tileW + gapX);
            int rr = (y - gridY) / (tileH + gapY);
            if (x >= gridX && y >= gridY && c >= 0 && c < cols && rr >= 0 && rr < rows) {
                int ii = rr * cols + c;
                if (ii >= 0 && ii < 8) idx = ii;
            }
        }
        if (idx >= 0) {
            long now = System.currentTimeMillis();
            if (idx == sel && idx == lastTapIdx && now - lastTapTime < 700L) {
                lastTapTime = 0;
                focus = 1;
                sel = idx;
                confirmInsert();
                return;
            }
            boolean changed = (idx != sel);
            sel = idx;
            focus = 1;
            lastTapIdx = idx;
            lastTapTime = now;
            if (changed) midlet.previewBlock(inst, getBlockId());
            repaint();
        }
    }
}
