package com.musicdj;

import java.util.Vector;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

/**
 * Simple file browser used for Save Song (Select opens folders, "Save here" -> file name .mid)
 * and Load Song (Select opens folders or loads a .mdj/.mid file).
 *
 * List formatting: ".." (Up) always first, folders as "[DIR] Name", files as "Name.ext".
 * Left softkey "Select" (and center/fire) opens folders, loads files in Load mode, or activates
 * the "Save here" item in Save mode; Cancel is the right softkey.
 * For save-folder browsing folders plus "Save here" are shown; for loading, .mdj and .mid files are listed.
 */
public class FileBrowserCanvas extends Canvas {
    public static final int PURPOSE_SAVE_SONG = 0;
    public static final int PURPOSE_LOAD_SONG = 1;

    private static final String[] ROOT_FALLBACKS = {
        "file:///root/", "file:///c:/", "file:///e:/", "file:///d:/"
    };

    private MusicDJMidlet midlet;
    private Exporter fs;
    private int purpose = PURPOSE_SAVE_SONG;
    private boolean saveMode = true;
    private String titleText = "";

    private String[] roots = new String[0];
    private boolean rootsLevel = false;
    private String currentUrl = "";

    private Vector entries = new Vector();
    private int selected = 0;
    private int scroll = 0;

    private String statusMsg = "";
    private long statusUntil = 0;

    // layout
    private int w, h, titleH, pathH, listTop, footerH, rowH, visibleRows;

    // touch double-tap
    private int lastTapRow = -1;
    private long lastTapTime = 0;

    private static class Entry {
        String name;
        String url;
        boolean dir;
        boolean up;
        boolean saveHere;

        Entry(String name, String url, boolean dir, boolean up) {
            this(name, url, dir, up, false);
        }

        Entry(String name, String url, boolean dir, boolean up, boolean saveHere) {
            this.name = name;
            this.url = url;
            this.dir = dir;
            this.up = up;
            this.saveHere = saveHere;
        }
    }

    public FileBrowserCanvas(MusicDJMidlet midlet) {
        super();
        this.midlet = midlet;
    }

    // ---------------------------------------------------------------- public API
    public boolean open(int purpose, String title, Exporter fs) {
        if (fs == null) return false;
        this.fs = fs;
        this.purpose = purpose;
        this.saveMode = (purpose != PURPOSE_LOAD_SONG);
        this.titleText = title == null ? "" : title;
        this.statusMsg = "";
        this.statusUntil = 0;
        this.lastTapRow = -1;
        this.lastTapTime = 0;
        this.entries.removeAllElements();
        this.selected = 0;
        this.scroll = 0;
        this.rootsLevel = false;
        this.currentUrl = "";

        String[] rawRoots = null;
        try {
            rawRoots = fs.listRoots();
        } catch (Throwable t) {
            rawRoots = null;
        }
        Vector rv = new Vector();
        if (rawRoots != null) {
            for (int i = 0; i < rawRoots.length; i++) {
                String r = rawRoots[i];
                if (r == null) continue;
                r = r.trim();
                if (r.length() == 0) continue;
                boolean dup = false;
                for (int k = 0; k < rv.size(); k++) {
                    if (r.equals(rv.elementAt(k))) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) rv.addElement(r);
            }
        }
        if (rv.size() > 0) {
            roots = new String[rv.size()];
            for (int i = 0; i < roots.length; i++) roots[i] = (String) rv.elementAt(i);
            if (roots.length == 1) {
                if (openDir(rootUrl(roots[0]))) return true;
            }
            rootsLevel = true;
            currentUrl = "";
            buildRootsEntries();
            return true;
        }
        // listRoots() unsupported/empty: try well-known roots directly
        roots = new String[0];
        for (int i = 0; i < ROOT_FALLBACKS.length; i++) {
            if (openDir(ROOT_FALLBACKS[i])) {
                String raw = ROOT_FALLBACKS[i].substring("file:///".length());
                roots = new String[]{ raw };
                return true;
            }
        }
        return false;
    }

    public int getPurpose() {
        return purpose;
    }

    public boolean isSaveMode() {
        return saveMode;
    }

    /** Current folder URL for saving, or null when the virtual roots list is shown. */
    public String getCurrentDir() {
        if (rootsLevel || currentUrl.length() == 0) return null;
        return currentUrl;
    }

    /** URL of the selected file in load mode, or null if ".." or a folder is selected. */
    public String getSelectedFileUrl() {
        Entry e = getSelected();
        if (e == null || e.up || e.dir || e.saveHere) return null;
        return e.url;
    }

    public void showMessage(String msg) {
        statusMsg = msg == null ? "" : msg;
        statusUntil = System.currentTimeMillis() + 2200L;
        repaint();
    }

    /** Enters the selected folder / goes up; for a selected file asks the MIDlet to load it. */
    public void activateSelected() {
        Entry e = getSelected();
        if (e == null) return;
        if (e.up) {
            goUp();
        } else if (e.saveHere) {
            midlet.fileBrowserSaveHere();
        } else if (e.dir) {
            if (!openDir(e.url)) showMessage(L.t("Cannot open folder", "Не удалось открыть папку"));
        } else {
            midlet.fileBrowserLoadFile(e.url);
        }
    }

    // ---------------------------------------------------------------- directory logic
    private Entry getSelected() {
        if (entries.size() == 0) return null;
        if (selected < 0) selected = 0;
        if (selected >= entries.size()) selected = entries.size() - 1;
        return (Entry) entries.elementAt(selected);
    }

    private static String ensureSlash(String url) {
        if (url == null) return "";
        return url.endsWith("/") ? url : (url + "/");
    }

    private String rootUrl(String rootName) {
        String r = rootName.trim();
        if (r.startsWith("file:///")) return ensureSlash(r);
        while (r.startsWith("/")) r = r.substring(1);
        return ensureSlash("file:///" + r);
    }

    private boolean isLoadableFile(String name) {
        String low = name.toLowerCase();
        return low.endsWith(".mdj") || low.endsWith(".mid");
    }

    private String parentUrl(String url) {
        if (url == null) return null;
        String u = url;
        while (u.endsWith("/") && u.length() > 8) u = u.substring(0, u.length() - 1);
        if (u.length() <= 8) return null;
        int idx = u.lastIndexOf('/');
        if (idx < 8) return null;
        String p = u.substring(0, idx + 1);
        if (p.length() <= 8) return null;
        return ensureSlash(p);
    }

    private boolean isRootUrl(String url) {
        if (url == null) return false;
        String u = ensureSlash(url);
        for (int i = 0; i < roots.length; i++) {
            if (u.equals(rootUrl(roots[i]))) return true;
        }
        return false;
    }

    private void insertSorted(Vector v, Entry e) {
        String key = e.name.toLowerCase();
        for (int i = 0; i < v.size(); i++) {
            Entry o = (Entry) v.elementAt(i);
            if (key.compareTo(o.name.toLowerCase()) < 0) {
                v.insertElementAt(e, i);
                return;
            }
        }
        v.addElement(e);
    }

    private boolean openDir(String url) {
        if (url == null || url.length() == 0) return false;
        url = ensureSlash(url);
        FsEntry[] list;
        try {
            list = fs.list(url);
        } catch (Throwable t) {
            return false;
        }
        Vector dirs = new Vector();
        Vector files = new Vector();
        if (list != null) {
            for (int i = 0; i < list.length; i++) {
                FsEntry fe = list[i];
                if (fe == null || fe.name == null) continue;
                String nm = fe.name;
                if (nm.length() == 0 || nm.equals(".") || nm.equals("..")) continue;
                if (fe.directory) {
                    insertSorted(dirs, new Entry(nm, ensureSlash(fe.url), true, false));
                } else if (!saveMode && isLoadableFile(nm)) {
                    insertSorted(files, new Entry(nm, fe.url, false, false));
                }
            }
        }
        entries.removeAllElements();
        entries.addElement(new Entry("..", "", true, true));
        if (saveMode) {
            // Two-softkey friendly: navigate with Select, then choose "Save here" to save in this folder.
            entries.addElement(new Entry("Save here", "", false, false, true));
        }
        for (int i = 0; i < dirs.size(); i++) entries.addElement(dirs.elementAt(i));
        for (int i = 0; i < files.size(); i++) entries.addElement(files.elementAt(i));
        currentUrl = url;
        rootsLevel = false;
        selected = entries.size() > 1 ? 1 : 0;
        scroll = 0;
        ensureSelectedVisible();
        repaint();
        return true;
    }

    private void buildRootsEntries() {
        entries.removeAllElements();
        entries.addElement(new Entry("..", "", true, true));
        for (int i = 0; i < roots.length; i++) {
            entries.addElement(new Entry(roots[i], rootUrl(roots[i]), true, false));
        }
        selected = entries.size() > 1 ? 1 : 0;
        scroll = 0;
        ensureSelectedVisible();
        repaint();
    }

    private void goUp() {
        if (rootsLevel) {
            showMessage(L.t("Top of file system", "Начало файловой системы"));
            return;
        }
        if (isRootUrl(currentUrl)) {
            rootsLevel = true;
            currentUrl = "";
            buildRootsEntries();
            return;
        }
        String parent = parentUrl(currentUrl);
        if (parent == null) {
            rootsLevel = true;
            currentUrl = "";
            buildRootsEntries();
            return;
        }
        if (!openDir(parent)) showMessage(L.t("Cannot open parent folder", "Не удалось открыть родительскую папку"));
    }

    private void moveSelection(int delta) {
        if (entries.size() == 0) return;
        int ns = selected + delta;
        if (ns < 0) ns = 0;
        if (ns >= entries.size()) ns = entries.size() - 1;
        if (ns != selected) {
            selected = ns;
            ensureSelectedVisible();
            repaint();
        }
    }

    // ---------------------------------------------------------------- layout / painting
    private void computeMetrics() {
        w = getWidth();
        h = getHeight();
        if (w <= 0) w = 176;
        if (h <= 0) h = 220;
        titleH = UIDraw.compactTitleHeight(w);
        Font pf = UIDraw.small();
        int pfh = pf.getHeight();
        pathH = pfh + 2;
        if (pathH < 10) pathH = 10;
        footerH = (h >= 100) ? (pfh + 2) : 0;
        listTop = titleH + pathH;
        int listH = h - listTop - footerH;
        if (listH < 10) listH = 10;
        Font rf = UIDraw.smallBold();
        int rfh = rf.getHeight();
        rowH = rfh + 5;
        if (rowH < 14) rowH = 14;
        int vr = listH / rowH;
        if (vr < 3) {
            rowH = rfh + 2;
            if (rowH < 12) rowH = 12;
            vr = listH / rowH;
            if (vr < 1) vr = 1;
        }
        visibleRows = vr;
    }

    private void ensureSelectedVisible() {
        if (visibleRows < 1) visibleRows = 1;
        if (entries.size() == 0) {
            selected = 0;
            scroll = 0;
            return;
        }
        if (selected < 0) selected = 0;
        if (selected >= entries.size()) selected = entries.size() - 1;
        if (selected < scroll) scroll = selected;
        if (selected >= scroll + visibleRows) scroll = selected - visibleRows + 1;
        int maxScroll = entries.size() - visibleRows;
        if (maxScroll < 0) maxScroll = 0;
        if (scroll > maxScroll) scroll = maxScroll;
        if (scroll < 0) scroll = 0;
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

        String rightInfo = saveMode ? L.t("Folders", "Папки") : L.t("Files", "Файлы");
        UIDraw.drawCompactTitleBar(g, w, titleH, titleText, false, rightInfo, UIDraw.C_TEMPO_TEXT);

        // path bar
        int py = titleH;
        g.setColor(0x17131d);
        g.fillRect(0, py, w, pathH);
        g.setColor(0x2a2333);
        g.fillRect(0, py + pathH - 1, w, 1);
        String path = rootsLevel ? "/" : FileUtil.displayPath(currentUrl);
        Font pf = UIDraw.small();
        int pty = py + (pathH - pf.getHeight()) / 2;
        g.setFont(pf);
        g.setColor(0xcdb8a8);
        g.setClip(4, py, w - 8, pathH);
        g.drawString((rootsLevel ? L.t("Roots: ", "Корни: ") : "") + path, 4, pty, Graphics.TOP | Graphics.LEFT);
        g.setClip(0, 0, w, h);

        // list rows
        Font rf = UIDraw.smallBold();
        for (int i = 0; i < visibleRows; i++) {
            int idx = scroll + i;
            if (idx >= entries.size()) break;
            Entry e = (Entry) entries.elementAt(idx);
            int y = listTop + i * rowH;
            boolean sel = (idx == selected);
            if (sel) {
                g.setColor(0x263a63);
                g.fillRect(0, y, w, rowH - 1);
                g.setColor(0xffd27a);
                g.fillRect(0, y, 3, rowH - 1);
            }
            String txt;
            int col;
            if (e.up) {
                txt = "..";
                col = sel ? 0xffffff : 0xffd27a;
            } else if (e.saveHere) {
                txt = L.t("Save here", "Сохранить здесь");
                col = sel ? 0xffffff : 0xa8e070;
            } else if (e.dir) {
                txt = "[DIR] " + e.name;
                col = sel ? 0xffffff : 0xcbdfff;
            } else {
                txt = e.name;
                col = sel ? 0xffffff : 0xf2e6d6;
            }
            int tx = 8;
            int ty = y + (rowH - rf.getHeight()) / 2;
            g.setFont(rf);
            g.setColor(col);
            g.setClip(tx, y, w - tx - 4, rowH);
            g.drawString(txt, tx, ty, Graphics.TOP | Graphics.LEFT);
            g.setClip(0, 0, w, h);
        }

        // footer hint / status
        if (footerH > 0) {
            Font f = UIDraw.small();
            String msg;
            boolean bright = false;
            long now = System.currentTimeMillis();
            if (statusMsg.length() > 0 && now < statusUntil) {
                msg = statusMsg;
                bright = true;
            } else if (saveMode) {
                msg = rootsLevel ? L.t("Open a folder first", "Сначала откройте папку") : L.t("Select: folder or Save here", "Выбор: папка или Сохранить здесь");
            } else {
                msg = rootsLevel ? L.t("Open a folder with .mdj/.mid", "Откройте папку с .mdj/.mid") : L.t("Select: file or folder", "Выбор: файл или папка");
            }
            int fy = h - footerH / 2 - 1;
            g.setClip(2, h - footerH, w - 4, footerH);
            UIDraw.drawCentered(g, msg, w / 2, fy, f, bright ? 0xffffff : 0x9f8e82);
            g.setClip(0, 0, w, h);
        }
    }

    // ---------------------------------------------------------------- input
    protected void keyPressed(int keyCode) {
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) {
            moveSelection(-1);
        } else if (act == Canvas.DOWN) {
            moveSelection(1);
        } else if (act == Canvas.LEFT) {
            goUp();
        } else if (act == Canvas.RIGHT) {
            activateSelected();
        } else if (act == Canvas.FIRE || keyCode == Canvas.KEY_NUM5) {
            activateSelected();
        } else if (keyCode == Canvas.KEY_NUM0) {
            midlet.fileBrowserCancel();
        } else if (keyCode == -8 || keyCode == 127) {
            goUp();
        }
    }

    protected void keyRepeated(int keyCode) {
        int act = getGameAction(keyCode);
        if (act == Canvas.UP) moveSelection(-1);
        else if (act == Canvas.DOWN) moveSelection(1);
    }

    protected void pointerPressed(int x, int y) {
        computeMetrics();
        if (y < listTop) return;
        int row = (y - listTop) / rowH;
        if (row < 0 || row >= visibleRows) return;
        int idx = scroll + row;
        if (idx < 0 || idx >= entries.size()) return;
        long now = System.currentTimeMillis();
        if (idx == selected && idx == lastTapRow && now - lastTapTime < 700L) {
            lastTapTime = 0;
            activateSelected();
            return;
        }
        selected = idx;
        lastTapRow = idx;
        lastTapTime = now;
        ensureSelectedVisible();
        repaint();
    }
}
