package com.musicdj;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * MusicDJ main screen (MIDP 2.0 Canvas).
 *
 * Normal mode:
 *  - left softkey "Select": choose block for the selected cell (opens picker)
 *  - right softkey "Menu": options menu
 *  - center / fire / 5: Play / Stop
 *  - arrows navigate with wrap-around (left at the first bar jumps to the last, etc.)
 *  - # opens the Bars action menu, * opens the Cells action menu
 *  - very small screens show a single instrument row (Up/Down switches row with wrap)
 *
 * Modal edit modes (started from Bars / Cells action menus):
 *  - REMOVE_BAR, ADD_BARS, DUPLICATE_SELECT / DUPLICATE_SIDE,
 *  - COPY_BAR, PASTE_BAR_SELECT / PASTE_BAR_SIDE,
 *  - COPY_BLOCK (cell), PASTE_BLOCK (multi-paste cells applied immediately; Back exits), CLEAR_BLOCK (cell)
 * Left softkey is "Select" (or "OK" for Add / Duplicate-side / Paste-bar-side), right softkey is
 * "Cancel" (or "Back" to apply multi-cell Paste). No digit shortcuts are used in edit modes.
 */
public class MainCanvas extends Canvas {
    public static final int MODE_NORMAL = 0;
    public static final int MODE_REMOVE_BAR = 1;
    public static final int MODE_ADD_BARS = 2;
    public static final int MODE_DUPLICATE_SELECT = 3;
    public static final int MODE_DUPLICATE_SIDE = 4;
    public static final int MODE_COPY_BLOCK = 5;
    public static final int MODE_PASTE_BLOCK = 6;
    public static final int MODE_CLEAR_BLOCK = 7;
    public static final int MODE_COPY_BAR = 8;
    public static final int MODE_PASTE_BAR_SELECT = 9;
    public static final int MODE_PASTE_BAR_SIDE = 10;

    private MusicDJMidlet midlet;

    private int cursorRow = 0;
    private int cursorCol = 0;
    private int viewCol = 0;

    private boolean playing = false;
    private boolean preview = false;
    private int playCol = -1;

    private int mode = MODE_NORMAL;
    private int editClip = 0;
    private int addBaseCols = 15;
    private int addTargetCols = 15;
    private int dupSourceCol = 0;
    private boolean dupAfter = true;
    // Paste Bar insertion position: 0 = before, 1 = here (replace selected bar), 2 = after
    private int pastePos = 1;

    // adaptive layout
    private int w, h, titleH, iconW, visibleCols, colW, headerH;
    private int rowsTop, rowH, laneH, bubbleD, footerH;
    private int laneX, laneW;
    private boolean oneLine = false;
    private int oneLineLaneY = 0;

    // transient status line
    private String statusMsg = "";
    private long statusUntil = 0;

    // double-tap detection
    private int lastTapRow = -1, lastTapCol = -1;
    private long lastTapTime = 0;
    // drag-to-scroll (normal mode)
    private boolean dragging = false;
    private int dragStartX = 0, dragStartView = 0;

    public MainCanvas(MusicDJMidlet midlet) {
        super();
        this.midlet = midlet;
    }

    public int getMode() {
        return mode;
    }

    public int getCursorRow() {
        return cursorRow;
    }

    public int getCursorCol() {
        return cursorCol;
    }

    public void setCursor(int r, int c) {
        Song s = midlet.getSong();
        cursorRow = UIDraw.clamp(r, 0, 3);
        cursorCol = UIDraw.clamp(c, 0, s.cols - 1);
        ensureCursorVisible();
        repaint();
    }

    public void onSongChanged() {
        Song s = midlet.getSong();
        cursorRow = UIDraw.clamp(cursorRow, 0, 3);
        cursorCol = UIDraw.clamp(cursorCol, 0, s.cols - 1);
        if (mode == MODE_ADD_BARS) {
            addBaseCols = s.cols;
            addTargetCols = s.cols;
            cursorCol = s.cols - 1;
        }
        ensureCursorVisible();
        repaint();
    }

    public void setStatus(String msg) {
        statusMsg = msg == null ? "" : msg;
        statusUntil = System.currentTimeMillis() + 2200L;
        repaint();
    }

    /**
     * Keeps the playhead near the left-middle with a look-ahead margin:
     * 6 visible columns -> playhead in column idx 2 (3 columns visible after it),
     * 5 visible columns -> exact middle (idx 2, 2 columns after it).
     */
    private int playbackAnchor() {
        int vc = visibleCols;
        if (vc < 1) vc = 1;
        return vc - 1 - vc / 2;
    }

    private void followPlayback() {
        if (playCol < 0) return;
        int desired = playCol - playbackAnchor();
        viewCol = UIDraw.clamp(desired, 0, maxViewCol());
    }

    public void setPlayback(int col, boolean isPlaying, boolean isPreview) {
        playing = isPlaying;
        preview = isPreview;
        playCol = col;
        if (playing && !preview && mode == MODE_NORMAL && col >= 0) {
            computeMetrics();
            followPlayback();
        }
        repaint();
    }

    // ---------------------------------------------------------------- edit modes
    public void enterEditMode(int newMode, int clipValue) {
        mode = newMode;
        editClip = clipValue;
        lastTapRow = -1;
        lastTapCol = -1;
        lastTapTime = 0;
        dragging = false;
        computeMetrics();
        Song s = midlet.getSong();
        if (mode == MODE_ADD_BARS) {
            addBaseCols = s.cols;
            addTargetCols = s.cols;
            cursorRow = UIDraw.clamp(cursorRow, 0, 3);
            cursorCol = s.cols - 1;
            int maxV = maxViewCol();
            viewCol = UIDraw.clamp(cursorCol - visibleCols + 1, 0, maxV);
        } else if (mode == MODE_DUPLICATE_SIDE) {
            // entered via primaryAction from DUPLICATE_SELECT
            cursorCol = dupSourceCol;
            ensureCursorVisible();
        } else {
            cursorRow = UIDraw.clamp(cursorRow, 0, 3);
            cursorCol = UIDraw.clamp(cursorCol, 0, s.cols - 1);
            ensureCursorVisible();
        }
        repaint();
    }

    public void cancelEditMode() {
        if (mode == MODE_NORMAL) return;
        mode = MODE_NORMAL;
        editClip = 0;
        Song s = midlet.getSong();
        cursorCol = UIDraw.clamp(cursorCol, 0, s.cols - 1);
        ensureCursorVisible();
        repaint();
    }

    /** Performs the primary action of the current modal mode (Select / OK). */
    public void primaryAction() {
        if (mode == MODE_NORMAL) return;
        Song s = midlet.getSong();

        if (mode == MODE_REMOVE_BAR) {
            int col = cursorCol;
            if (s.cols <= 1) {
                setStatus(L.t("Cannot remove the last bar", "Нельзя удалить последний такт"));
                return;
            }
            for (int c = col; c < s.cols - 1; c++) {
                for (int r = 0; r < 4; r++) s.tile[r][c] = s.tile[r][c + 1];
            }
            for (int r = 0; r < 4; r++) s.tile[r][s.cols - 1] = 0;
            s.cols--;
            cursorCol = UIDraw.clamp(col, 0, s.cols - 1);
            // Multi-remove: stay in mode; Back exits (changes are already applied)
            ensureCursorVisible();
            setStatus(L.t("Removed bar " + (col + 1), "Такт " + (col + 1) + " удалён"));
            repaint();
            return;
        }

        if (mode == MODE_ADD_BARS) {
            int old = s.cols;
            int target = addTargetCols;
            if (target < old) target = old;
            if (target > Song.MAX_COLS) target = Song.MAX_COLS;
            for (int c = old; c < target; c++) {
                for (int r = 0; r < 4; r++) s.tile[r][c] = 0;
            }
            s.cols = target;
            cursorCol = target - 1;
            finishMode(L.t("Bars: " + target, "Тактов: " + target));
            return;
        }

        if (mode == MODE_DUPLICATE_SELECT) {
            dupSourceCol = cursorCol;
            dupAfter = true;
            cursorCol = dupSourceCol;
            mode = MODE_DUPLICATE_SIDE;
            ensureCursorVisible();
            midlet.onEditModeChanged();
            repaint();
            return;
        }

        if (mode == MODE_DUPLICATE_SIDE) {
            if (s.cols >= Song.MAX_COLS) {
                setStatus(L.t("Maximum number of bars reached", "Достигнут максимум тактов"));
                return;
            }
            int src = dupSourceCol;
            int insertAt = dupAfter ? src + 1 : src;
            int[] vals = new int[4];
            for (int r = 0; r < 4; r++) vals[r] = s.tile[r][src];
            for (int c = s.cols - 1; c >= insertAt; c--) {
                for (int r = 0; r < 4; r++) s.tile[r][c + 1] = s.tile[r][c];
            }
            for (int r = 0; r < 4; r++) s.tile[r][insertAt] = vals[r];
            s.cols++;
            cursorCol = insertAt;
            // Multi-duplicate: back to column selection, stay in mode; Back exits
            mode = MODE_DUPLICATE_SELECT;
            ensureCursorVisible();
            midiAfterAction();
            setStatus(L.t("Duplicated bar " + (src + 1) + (dupAfter ? " after" : " before"), "Такт " + (src + 1) + (dupAfter ? " продублирован после" : " продублирован перед")));
            repaint();
            return;
        }

        if (mode == MODE_COPY_BAR) {
            int col = cursorCol;
            int[] vals = new int[4];
            for (int r = 0; r < 4; r++) vals[r] = s.tile[r][col];
            midlet.setBarClipboard(vals);
            finishMode(L.t("Copied bar " + (col + 1), "Такт " + (col + 1) + " скопирован"));
            return;
        }

        if (mode == MODE_PASTE_BAR_SELECT) {
            pastePos = 1; // default: Paste Here (replace selected bar)
            ensureCursorVisible();
            mode = MODE_PASTE_BAR_SIDE;
            midlet.onEditModeChanged();
            repaint();
            return;
        }

        if (mode == MODE_PASTE_BAR_SIDE) {
            int target = cursorCol;
            if (pastePos == 1) {
                // Here: put the copied bar into the selected bar (replace its 4 tracks)
                for (int r = 0; r < 4; r++) s.tile[r][target] = midlet.getBarClip(r);
                cursorCol = target;
                mode = MODE_PASTE_BAR_SELECT;
                ensureCursorVisible();
                midiAfterAction();
                setStatus(L.t("Pasted bar into " + (target + 1), "Такт вставлен в " + (target + 1)));
                repaint();
                return;
            }
            if (s.cols >= Song.MAX_COLS) {
                setStatus(L.t("Maximum number of bars reached", "Достигнут максимум тактов"));
                return;
            }
            int insertAt = (pastePos == 2) ? target + 1 : target;
            for (int c = s.cols - 1; c >= insertAt; c--) {
                for (int r = 0; r < 4; r++) s.tile[r][c + 1] = s.tile[r][c];
            }
            for (int r = 0; r < 4; r++) s.tile[r][insertAt] = midlet.getBarClip(r);
            s.cols++;
            cursorCol = insertAt;
            mode = MODE_PASTE_BAR_SELECT;
            ensureCursorVisible();
            midiAfterAction();
            setStatus(L.t("Pasted bar " + (pastePos == 2 ? "after " : "before ") + (target + 1), "Такт вставлен " + (pastePos == 2 ? "после " : "перед ") + (target + 1)));
            repaint();
            return;
        }

        if (mode == MODE_COPY_BLOCK) {
            int v = s.tile[cursorRow][cursorCol];
            midlet.setClipboardValue(v);
            finishMode(v != 0 ? L.t("Copied cell " + v, "Скопирована ячейка " + v) : L.t("Copied empty cell", "Скопирована пустая ячейка"));
            return;
        }

        if (mode == MODE_PASTE_BLOCK) {
            // Multi-paste mode: apply immediately to the current cell; stays in mode for more cells.
            s.tile[cursorRow][cursorCol] = editClip;
            repaint();
            return;
        }

        if (mode == MODE_CLEAR_BLOCK) {
            // Multi-clear: clear immediately, stay in mode; Back exits
            s.tile[cursorRow][cursorCol] = 0;
            repaint();
            return;
        }
    }

    private void midiAfterAction() {
        midlet.onEditModeChanged();
    }

    /** Modes where actions apply immediately and the right softkey is Back (exit mode). */
    public boolean isBackToFinishMode() {
        return mode == MODE_PASTE_BLOCK || mode == MODE_CLEAR_BLOCK || mode == MODE_REMOVE_BAR ||
                mode == MODE_DUPLICATE_SELECT || mode == MODE_DUPLICATE_SIDE ||
                mode == MODE_PASTE_BAR_SELECT || mode == MODE_PASTE_BAR_SIDE;
    }

    private void finishMode(String msg) {
        mode = MODE_NORMAL;
        editClip = 0;
        Song s = midlet.getSong();
        cursorRow = UIDraw.clamp(cursorRow, 0, 3);
        cursorCol = UIDraw.clamp(cursorCol, 0, s.cols - 1);
        ensureCursorVisible();
        midlet.onEditModeChanged();
        setStatus(msg);
    }

    private boolean isColumnMode() {
        return mode == MODE_REMOVE_BAR || mode == MODE_DUPLICATE_SELECT || mode == MODE_DUPLICATE_SIDE ||
                mode == MODE_COPY_BAR || mode == MODE_PASTE_BAR_SELECT || mode == MODE_PASTE_BAR_SIDE;
    }

    private boolean isInsertSideMode() {
        return mode == MODE_DUPLICATE_SIDE || mode == MODE_PASTE_BAR_SIDE;
    }

    private boolean isBlockMode() {
        return mode == MODE_COPY_BLOCK || mode == MODE_PASTE_BLOCK || mode == MODE_CLEAR_BLOCK;
    }

    private int editColsCount() {
        if (mode == MODE_ADD_BARS) return addTargetCols;
        return midlet.getSong().cols;
    }

    private int maxViewCol() {
        int mv = editColsCount() - visibleCols;
        return mv < 0 ? 0 : mv;
    }

    private int columnTint() {
        if (mode == MODE_REMOVE_BAR) return 0x3d1418;
        if (mode == MODE_DUPLICATE_SIDE || mode == MODE_PASTE_BAR_SIDE) return 0x3a3418;
        if (mode == MODE_DUPLICATE_SELECT || mode == MODE_COPY_BAR) return 0x1f2f4a;
        if (mode == MODE_PASTE_BAR_SELECT) return 0x1f3a2a;
        if (mode == MODE_ADD_BARS) return 0x1f2f4a;
        return 0x272130;
    }

    private int columnAccent() {
        if (mode == MODE_REMOVE_BAR) return 0xff6b5a;
        if (mode == MODE_DUPLICATE_SIDE || mode == MODE_PASTE_BAR_SIDE) return 0xffd27a;
        if (mode == MODE_PASTE_BAR_SELECT) return 0xa8e070;
        if (mode == MODE_DUPLICATE_SELECT || mode == MODE_COPY_BAR) return 0x8fd2ff;
        if (mode == MODE_ADD_BARS) return 0x8fd2ff;
        return 0xffd070;
    }

    // ---------------------------------------------------------------- layout
    private void computeMetrics() {
        w = getWidth();
        h = getHeight();
        if (w <= 0) w = 176;
        if (h <= 0) h = 220;

        titleH = UIDraw.compactTitleHeight(w);

        iconW = w * 36 / 176;
        if (iconW < 15) iconW = 15;
        if (iconW > w / 3) iconW = w / 3;

        headerH = w * 14 / 176;
        if (headerH < 9) headerH = 9;
        if (headerH > 20) headerH = 20;

        footerH = (h >= 120) ? UIDraw.small().getHeight() : 0;

        rowsTop = titleH + headerH + 3;
        int avail = h - rowsTop - footerH - 1;
        if (avail < 4) avail = 4;
        int innerW = w - iconW - 1;

        // Very small screens: show one instrument line at a time.
        oneLine = (avail < 4 * 24) || (w <= 130 && avail < 4 * 30);

        if (oneLine) {
            visibleCols = innerW / 24;
            if (visibleCols > 6) visibleCols = 6;
            if (visibleCols < 3) visibleCols = 3;
            colW = innerW / visibleCols;
            if (colW < 6) colW = 6;
            int wantLane = w * 48 / 176;
            if (wantLane < 34) wantLane = 34;
            laneH = avail - 2;
            if (laneH > wantLane) laneH = wantLane;
            if (laneH < 12) laneH = 12;
            rowH = avail;
            oneLineLaneY = rowsTop + (avail - laneH) / 2;
            bubbleD = colW - 5;
            int maxD = laneH - 9;
            if (bubbleD > maxD) bubbleD = maxD;
            if (bubbleD > 28) bubbleD = 28;
            if (bubbleD < 11) bubbleD = 11;
        } else {
            visibleCols = 6;
            if (w < 150) visibleCols = 5;
            if (w < 120) visibleCols = 4;
            if (w < 96) visibleCols = 3;
            while (visibleCols > 3 && innerW / visibleCols < 15) visibleCols--;
            if (visibleCols < 2) visibleCols = 2;
            colW = innerW / visibleCols;
            if (colW < 8) colW = 8;

            rowH = avail / 4;
            if (rowH < 9) rowH = 9;
            int maxLane = w * 29 / 176;
            if (maxLane < 18) maxLane = 18;
            laneH = rowH - 2;
            if (laneH > maxLane) laneH = maxLane;
            if (laneH < 10) laneH = 10;
            if (laneH > rowH) laneH = rowH;

            bubbleD = colW - 5;
            int maxD = laneH - 9;
            if (bubbleD > maxD) bubbleD = maxD;
            if (bubbleD > 26) bubbleD = 26;
            if (bubbleD < 11) bubbleD = 11;
        }

        laneX = iconW;
        laneW = w - iconW - 1;
    }

    private void ensureCursorVisible() {
        computeMetrics();
        int cc = editColsCount();
        if (cc < 1) cc = 1;
        Song s = midlet.getSong();
        int maxRow = 3;
        cursorRow = UIDraw.clamp(cursorRow, 0, maxRow);
        if (mode == MODE_ADD_BARS) {
            cursorCol = addTargetCols - 1;
        } else {
            cursorCol = UIDraw.clamp(cursorCol, 0, s.cols - 1);
        }
        if (cursorCol < viewCol) viewCol = cursorCol;
        if (cursorCol >= viewCol + visibleCols) viewCol = cursorCol - visibleCols + 1;
        viewCol = UIDraw.clamp(viewCol, 0, maxViewCol());
    }

    private void moveCursor(int dr, int dc) {
        if (mode == MODE_NORMAL && midlet.isPlaying()) return;
        Song s = midlet.getSong();

        if (mode == MODE_DUPLICATE_SIDE) {
            if (dc != 0) {
                dupAfter = !dupAfter;
                repaint();
            }
            return;
        }
        if (mode == MODE_PASTE_BAR_SIDE) {
            if (dc != 0) {
                pastePos = (pastePos + (dc > 0 ? 1 : 2)) % 3;
                repaint();
            }
            return;
        }

        if (mode == MODE_ADD_BARS) {
            if (dr != 0) {
                cursorRow = (cursorRow + dr + 4) % 4;
            }
            if (dc != 0) {
                int nt = addTargetCols + dc;
                if (nt < addBaseCols) nt = addBaseCols;
                if (nt > Song.MAX_COLS) nt = Song.MAX_COLS;
                if (nt != addTargetCols) {
                    addTargetCols = nt;
                    cursorCol = addTargetCols - 1;
                    ensureCursorVisible();
                    repaint();
                }
            } else {
                repaint();
            }
            return;
        }

        // Normal + all selection modes: wrap-around navigation.
        if (dc != 0) {
            int cols = s.cols;
            if (cols < 1) cols = 1;
            cursorCol = ((cursorCol + dc) % cols + cols) % cols;
        }
        if (dr != 0) {
            if (oneLine) {
                int nr = (cursorRow + dr + 4) % 4;
                if (nr != cursorRow) {
                    cursorRow = nr;
                    if (mode == MODE_NORMAL) setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                }
            } else {
                cursorRow = (cursorRow + dr + 4) % 4;
            }
        }
        ensureCursorVisible();
        repaint();
    }

    protected void sizeChanged(int nw, int nh) {
        computeMetrics();
        ensureCursorVisible();
        repaint();
    }

    // ---------------------------------------------------------------- painting
    private String modeHint() {
        if (mode == MODE_REMOVE_BAR) return L.t("Remove bar", "Удалить такт");
        if (mode == MODE_ADD_BARS) return L.t("Add bars: " + addTargetCols, "Добавить такты: " + addTargetCols);
        if (mode == MODE_DUPLICATE_SELECT) return L.t("Duplicate bar", "Дублировать такт");
        if (mode == MODE_DUPLICATE_SIDE) {
            return L.t("Duplicate " + (dupAfter ? "after" : "before"),
                    "Дублировать " + (dupAfter ? "после" : "перед"));
        }
        if (mode == MODE_COPY_BAR) return L.t("Copy bar", "Копировать такт");
        if (mode == MODE_PASTE_BAR_SELECT) return L.t("Paste bar", "Вставить такт");
        if (mode == MODE_PASTE_BAR_SIDE) {
            String en = "Paste " + (pastePos == 0 ? "before" : (pastePos == 1 ? "here" : "after"));
            String ru = "Вставка " + (pastePos == 0 ? "до" : (pastePos == 1 ? "сюда" : "после"));
            return L.t(en, ru);
        }
        if (mode == MODE_COPY_BLOCK) return L.t("Copy cell", "Копировать ячейку");
        if (mode == MODE_PASTE_BLOCK) return L.t("Paste cell " + editClip, "Вставить ячейку " + editClip);
        if (mode == MODE_CLEAR_BLOCK) return L.t("Clear cell", "Очистить ячейку");
        return null;
    }

    private void drawFooterText(Graphics g, String msg, int color) {
        Font f = UIDraw.small();
        int fh = f.getHeight();
        int cy = h - fh / 2 - 1;
        if (footerH == 0) {
            g.setColor(0x09090c);
            g.fillRect(0, h - fh - 2, w, fh + 2);
        }
        g.setClip(1, h - fh - 2, w - 2, fh + 2);
        UIDraw.drawCentered(g, msg, w / 2, cy, f, color);
        g.setClip(0, 0, w, h);
    }

    protected void paint(Graphics g) {
        computeMetrics();
        if (mode == MODE_NORMAL && playing && playCol >= 0) {
            // While playing, the view follows the playhead instead of the editing cursor;
            // otherwise ensureCursorVisible() would snap the grid back to a far-away cursor.
            followPlayback();
        } else {
            ensureCursorVisible();
        }
        Song song = midlet.getSong();
        int colsCount = editColsCount();

        g.setColor(UIDraw.C_BG);
        g.fillRect(0, 0, w, h);

        // compact flat title bar; in Add / Duplicate-side modes right info shows the mode value
        String rightText;
        int rightColor = UIDraw.C_TEMPO_TEXT;
        if (mode == MODE_ADD_BARS) {
            rightText = L.t("Bars: " + addTargetCols, "Тактов: " + addTargetCols);
            rightColor = 0xffd27a;
        } else if (mode == MODE_DUPLICATE_SIDE) {
            rightText = L.t(dupAfter ? "Dup after" : "Dup before", dupAfter ? "Дубль после" : "Дубль до");
            rightColor = 0xffd27a;
        } else if (mode == MODE_PASTE_BAR_SIDE) {
            rightText = L.t((pastePos == 0) ? "Paste before" : (pastePos == 1 ? "Paste here" : "Paste after"), (pastePos == 0) ? "Вставка до" : (pastePos == 1 ? "Вставка сюда" : "Вставка после"));
            rightColor = 0xffd27a;
        } else {
            rightText = song.bpm + " BPM";
        }
        UIDraw.drawCompactTitleBar(g, w, titleH, "MusicDJ", false, rightText, rightColor);

        // bar-number pill
        int pillX = iconW;
        int pillY = titleH + 2;
        int pillW = w - iconW; // flush to the right screen edge (no right rounding)
        int pillH = headerH;
        UIDraw.drawPill(g, pillX, pillY, pillW, pillH);
        int pillCY = pillY + pillH / 2;
        Font nf = UIDraw.smallBold();
        for (int i = 0; i < visibleCols; i++) {
            int col = viewCol + i;
            if (col >= colsCount) break;
            int cx = iconW + i * colW + colW / 2;
            int color = 0x33364e;
            boolean selCol = (col == cursorCol);
            boolean previewCol = (mode == MODE_ADD_BARS && col >= song.cols);
            if (previewCol) color = 0x5a5e78;
            if (selCol) color = 0x0c0c16;
            if (mode == MODE_NORMAL && playing && col == playCol) color = 0xb01610;
            UIDraw.drawCentered(g, "" + (col + 1), cx, pillCY, nf, color);
            if (mode == MODE_NORMAL && playing && col == playCol) {
                g.setColor(0xd02818);
                g.fillRect(cx - 4, pillY + pillH - 3, 8, 2);
            } else if (selCol) {
                g.setColor(mode == MODE_NORMAL ? 0x20223a : columnAccent());
                g.fillRect(cx - 3, pillY + pillH - 3, 6, 2);
            }
        }

        // rows
        int rowsToDraw = oneLine ? 1 : 4;
        for (int slot = 0; slot < rowsToDraw; slot++) {
            int r = oneLine ? cursorRow : slot;
            int laneY;
            if (oneLine) {
                laneY = oneLineLaneY;
            } else {
                int slotTop = rowsTop + slot * rowH;
                laneY = slotTop + (rowH - laneH) / 2;
            }
            int cy = laneY + laneH / 2;

            if (oneLine) {
                UIDraw.drawInstrumentIcon(g, r, 1, laneY, iconW - 2, laneH);
            } else {
                // Use the whole row slot height for icon fitting so the 32px variant can be
                // chosen even when the visible lane strip itself is shorter (e.g. 176x220).
                int iconSlotTop = rowsTop + slot * rowH;
                UIDraw.drawInstrumentIcon(g, r, 1, iconSlotTop, iconW - 2, rowH);
            }

            g.setColor(UIDraw.C_LANE);
            g.fillRect(laneX, laneY, laneW, laneH);
            g.setColor(UIDraw.C_LANE_EDGE);
            g.fillRect(laneX, laneY, laneW, 1);
            g.setColor(UIDraw.C_LANE_SHADOW);
            g.fillRect(laneX, laneY + laneH - 1, laneW, 1);

            for (int i = 0; i < visibleCols; i++) {
                int col = viewCol + i;
                if (col >= colsCount) break;
                int cellLeft = iconW + i * colW;
                int cx = cellLeft + colW / 2;
                int tile = (col < song.cols) ? song.tile[r][col] : 0;
                boolean playHere = (mode == MODE_NORMAL && playing && col == playCol);
                boolean colSel = (isColumnMode() && col == cursorCol);
                boolean cellSel = (r == cursorRow && col == cursorCol);
                boolean pasteMode = (mode == MODE_PASTE_BLOCK);
                boolean blockSel = ((mode == MODE_COPY_BLOCK || mode == MODE_CLEAR_BLOCK) && cellSel);

                // cell background tint
                if (playHere) {
                    g.setColor(0x272130);
                    g.fillRect(cellLeft + 1, laneY + 1, colW - 1, laneH - 2);
                }
                if (colSel || (mode == MODE_ADD_BARS && col == cursorCol)) {
                    g.setColor(columnTint());
                    g.fillRect(cellLeft + 1, laneY + 1, colW - 1, laneH - 2);
                }
                if (pasteMode) {
                    if (cellSel) {
                        g.setColor(0x24365c);
                        g.fillRect(cellLeft + 1, laneY + 1, colW - 1, laneH - 2);
                    }
                } else if (blockSel) {
                    g.setColor(mode == MODE_CLEAR_BLOCK ? 0x3a1418 : 0x24365c);
                    g.fillRect(cellLeft + 1, laneY + 1, colW - 1, laneH - 2);
                }

                // cell content
                if (tile == 0) {
                    g.setColor(UIDraw.C_DOT);
                    if (colW >= 16) {
                        g.fillRect(cx - 4, cy, 2, 1);
                        g.fillRect(cx + 2, cy, 2, 1);
                    } else {
                        g.fillRect(cx - 1, cy, 2, 1);
                    }
                } else {
                    boolean green = (mode == MODE_NORMAL && cellSel);
                    UIDraw.drawBubble(g, cx, cy, bubbleD, green, tile);
                }

                // selection decorations
                if (mode == MODE_NORMAL && cellSel) {
                    int triW = bubbleD / 3;
                    if (triW < 3) triW = 3;
                    if (triW > 5) triW = 5;
                    int triH = triW + triW / 2;
                    int triY = cy + bubbleD / 2 + 1;
                    if (triY + triH > laneY + laneH - 1) triY = laneY + laneH - 1 - triH;
                    UIDraw.drawCursorTriangle(g, cx, triY, triW);
                }
                if (colSel || (mode == MODE_ADD_BARS && col == cursorCol)) {
                    int accent = columnAccent();
                    g.setColor(accent);
                    g.fillRect(cellLeft + 1, laneY, colW - 2, 1);
                    g.fillRect(cellLeft + 1, laneY + laneH - 1, colW - 2, 1);
                }
                if (pasteMode) {
                    if (cellSel) {
                        g.setColor(0xffd27a);
                        g.drawRect(cellLeft + 1, laneY + 1, colW - 3, laneH - 3);
                    }
                } else if (blockSel) {
                    int accent = (mode == MODE_CLEAR_BLOCK) ? 0xff6b5a : 0xffd27a;
                    g.setColor(accent);
                    g.drawRect(cellLeft + 1, laneY + 1, colW - 3, laneH - 3);
                    int triW = bubbleD / 3;
                    if (triW < 3) triW = 3;
                    if (triW > 5) triW = 5;
                    int triH = triW + triW / 2;
                    int triY = cy + bubbleD / 2 + 1;
                    if (triY + triH > laneY + laneH - 1) triY = laneY + laneH - 1 - triH;
                    UIDraw.drawCursorTriangle(g, cx, triY, triW);
                }
                if (playHere) {
                    g.setColor(0xffd070);
                    g.fillRect(cx - colW / 2 + 2, laneY, colW - 4, 1);
                    g.fillRect(cx - colW / 2 + 2, laneY + laneH - 1, colW - 4, 1);
                }
            }
        }

        // Insert-side arrow (Duplicate Bar / Paste Bar before/after) or centered Here arrow
        if (isInsertSideMode()) {
            int idxInView = cursorCol - viewCol;
            if (idxInView >= 0 && idxInView < visibleCols) {
                int cellLeft = iconW + idxInView * colW;
                int cellRight = cellLeft + colW;
                int size = 4;
                int acy = titleH + 2 + headerH / 2;
                if (mode == MODE_PASTE_BAR_SIDE && pastePos == 1) {
                    UIDraw.drawHereArrow(g, cellLeft + colW / 2, acy, size);
                } else {
                    boolean right = (mode == MODE_PASTE_BAR_SIDE) ? (pastePos == 2) : dupAfter;
                    int ax = right ? cellRight : cellLeft;
                    if (right) {
                        int maxX = w - size * 2 - 1;
                        if (ax > maxX) ax = maxX;
                    } else {
                        int minX = size * 2 + 1;
                        if (ax < minX) ax = minX;
                    }
                    UIDraw.drawEdgeArrow(g, ax, acy, right, size);
                }
            }
        }

        // footer: mode hint (with digits), else transient status
        if (mode != MODE_NORMAL) {
            String hint = modeHint();
            if (hint != null) drawFooterText(g, hint, 0xffffff);
        } else {
            long now = System.currentTimeMillis();
            if (statusMsg.length() > 0 && now < statusUntil) {
                drawFooterText(g, statusMsg, 0xffffff);
            }
        }
    }

    // ---------------------------------------------------------------- input
    protected void keyPressed(int keyCode) {
        if (mode == MODE_NORMAL) {
            if (midlet.isPlaying()) {
                int act = getGameAction(keyCode);
                if (act == Canvas.FIRE || keyCode == Canvas.KEY_NUM5) {
                    midlet.togglePlayStop();
                } else if (oneLine && (act == Canvas.UP || act == Canvas.DOWN)) {
                    // small screens: let the user scroll instrument rows while playback continues
                    cursorRow = (cursorRow + (act == Canvas.UP ? 3 : 1)) % 4;
                    setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                    repaint();
                }
                return;
            }
            int act = getGameAction(keyCode);
            if (act == Canvas.UP) {
                moveCursor(-1, 0);
            } else if (act == Canvas.DOWN) {
                moveCursor(1, 0);
            } else if (act == Canvas.LEFT) {
                moveCursor(0, -1);
            } else if (act == Canvas.RIGHT) {
                moveCursor(0, 1);
            } else if (act == Canvas.FIRE || keyCode == Canvas.KEY_NUM5) {
                // Settings -> Swap play and select actions swaps ONLY Select / Play here:
                // default: center = Play/Stop; swapped: center = Select (opens picker).
                if (midlet.isSwapPlaySelect()) {
                    midlet.openPicker(cursorRow, cursorCol);
                } else {
                    midlet.togglePlayStop();
                }
            } else if (keyCode == Canvas.KEY_POUND) {
                midlet.openBarsMenu();
            } else if (keyCode == Canvas.KEY_STAR) {
                midlet.openBlocksMenu();
            }
            return;
        }

        // modal modes: no digit shortcuts; softkeys Select/OK + Cancel and center/fire
        if (keyCode == -8 || keyCode == 127) {
            midlet.mainEditCancel();
            return;
        }
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) {
            moveCursor(-1, 0);
        } else if (act == Canvas.DOWN) {
            moveCursor(1, 0);
        } else if (act == Canvas.LEFT) {
            moveCursor(0, -1);
        } else if (act == Canvas.RIGHT) {
            moveCursor(0, 1);
        } else if (act == Canvas.FIRE) {
            midlet.mainEditPrimary();
        }
    }

    protected void keyRepeated(int keyCode) {
        if (mode == MODE_NORMAL && midlet.isPlaying()) {
            if (oneLine) {
                int act = getGameAction(keyCode);
                if (act == Canvas.UP) {
                    cursorRow = (cursorRow + 3) % 4;
                    setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                    repaint();
                } else if (act == Canvas.DOWN) {
                    cursorRow = (cursorRow + 1) % 4;
                    setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                    repaint();
                }
            }
            return;
        }
        if (isInsertSideMode()) return;
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) moveCursor(-1, 0);
        else if (act == Canvas.DOWN) moveCursor(1, 0);
        else if (act == Canvas.LEFT) moveCursor(0, -1);
        else if (act == Canvas.RIGHT) moveCursor(0, 1);
    }

    protected void pointerPressed(int x, int y) {
        computeMetrics();
        Song song = midlet.getSong();
        if (mode == MODE_NORMAL && midlet.isPlaying()) {
            if (oneLine && x < iconW && y >= rowsTop && (footerH == 0 || y < h - footerH - 2)) {
                cursorRow = (cursorRow + 1) % 4;
                setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                repaint();
            }
            return;
        }
        if (y < titleH) return;

        // pill row: tap a bar number (in Add mode this can extend the bar count)
        if (y < titleH + headerH + 3) {
            if (x >= iconW) {
                int col = viewCol + (x - iconW) / colW;
                int cc = editColsCount();
                if (col >= 0 && col < cc) {
                    if (mode == MODE_ADD_BARS) {
                        int nt = col + 1;
                        if (nt < addBaseCols) nt = addBaseCols;
                        if (nt > Song.MAX_COLS) nt = Song.MAX_COLS;
                        addTargetCols = nt;
                        cursorCol = addTargetCols - 1;
                        ensureCursorVisible();
                        repaint();
                    } else if (!isInsertSideMode()) {
                        cursorCol = col;
                        ensureCursorVisible();
                        repaint();
                    }
                }
            }
            return;
        }

        if (oneLine) {
            if (footerH > 0 && y > h - footerH - 2) return;
            if (x < iconW) {
                if (isInsertSideMode()) return;
                cursorRow = (cursorRow + 1) % 4;
                if (mode == MODE_NORMAL) setStatus(L.t("Row: ", "Дорожка: ") + L.instName(cursorRow));
                repaint();
                return;
            }
        }
        int r;
        if (oneLine) {
            r = cursorRow;
        } else {
            r = (y - rowsTop) / rowH;
            if (r < 0 || r > 3) return;
            if (x < iconW) {
                if (isInsertSideMode()) return;
                cursorRow = r;
                repaint();
                return;
            }
        }
        int col = viewCol + (x - iconW) / colW;
        if (col < 0 || col >= editColsCount()) return;
        if (isInsertSideMode()) return;
        if (mode == MODE_ADD_BARS) {
            cursorRow = r;
            repaint();
            return;
        }
        if (mode == MODE_PASTE_BLOCK) {
            // Multi-paste mode: tapping a cell pastes immediately; Back just exits the mode.
            cursorRow = r;
            cursorCol = col;
            ensureCursorVisible();
            song.tile[r][col] = editClip;
            dragging = false;
            repaint();
            return;
        }

        long now = System.currentTimeMillis();
        boolean same = (r == cursorRow && col == cursorCol && r == lastTapRow && col == lastTapCol &&
                now - lastTapTime < 700L);
        cursorRow = r;
        cursorCol = col;
        ensureCursorVisible();
        if (same) {
            lastTapTime = 0;
            if (mode == MODE_NORMAL) {
                midlet.openPicker(r, col);
            } else {
                midlet.mainEditPrimary();
            }
            return;
        }
        lastTapRow = r;
        lastTapCol = col;
        lastTapTime = now;
        dragging = true;
        dragStartX = x;
        dragStartView = viewCol;
        repaint();
    }

    protected void pointerDragged(int x, int y) {
        if (!dragging || mode != MODE_NORMAL || midlet.isPlaying()) return;
        int dx = x - dragStartX;
        int deltaCols = dx / (colW > 0 ? colW : 20);
        int nv = UIDraw.clamp(dragStartView - deltaCols, 0, maxViewCol());
        if (nv != viewCol) {
            viewCol = nv;
            repaint();
        }
    }

    protected void pointerReleased(int x, int y) {
        dragging = false;
    }
}
