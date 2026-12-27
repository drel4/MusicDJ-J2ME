package com.musicdj;

import java.io.UnsupportedEncodingException;

/**
 * MusicDJ Redux / PC-recreation project format (.mdj):
 *   {"format":1,"bpm":80,"data":[[...],[...],[...],[...]]}
 * Also accepts the same object with keys in any order and the legacy top-level 4-array form.
 * (Original phone MusicDJ loads MIDI with a SEM1 chunk; for that use Export MIDI .mid.)
 */
public class MdjCodec {
    public static String toJson(Song song) {
        StringBuffer sb = new StringBuffer(256);
        sb.append("{\"format\":1,\"bpm\":").append(song.bpm).append(",\"data\":[");
        for (int r = 0; r < 4; r++) {
            if (r > 0) sb.append(',');
            sb.append('[');
            for (int c = 0; c < song.cols; c++) {
                if (c > 0) sb.append(',');
                sb.append(song.tile[r][c]);
            }
            sb.append(']');
        }
        sb.append("]}");
        return sb.toString();
    }

    public static byte[] toBytes(Song song) {
        if (song == null) return null;
        String json = toJson(song);
        try {
            return json.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            return json.getBytes();
        }
    }

    public static boolean fromBytes(byte[] data, Song song) {
        if (data == null || data.length < 2 || data.length > 65536) return false;
        String text;
        try {
            text = new String(data, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            text = new String(data);
        }
        return fromJson(text, song);
    }

    public static boolean fromJson(String text, Song song) {
        if (text == null || song == null) return false;
        // Trim trailing NULs and whitespace, leading whitespace
        int end = text.length();
        while (end > 0) {
            char c = text.charAt(end - 1);
            if (c == '\0' || c == ' ' || c == '\t' || c == '\r' || c == '\n') end--;
            else break;
        }
        int start = 0;
        while (start < end) {
            char c = text.charAt(start);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') start++;
            else break;
        }
        if (start >= end) return false;
        String s = text.substring(start, end);

        int dataIdx = s.indexOf("\"data\"");
        if (dataIdx >= 0) {
            int bpm = 80;
            int bpmIdx = s.indexOf("\"bpm\"");
            if (bpmIdx >= 0) {
                int colon = s.indexOf(':', bpmIdx + 5);
                if (colon >= 0) {
                    int[] pos = new int[]{colon + 1};
                    int v = parseJsonInt(s, pos);
                    if (v != Integer.MIN_VALUE && v > 0) bpm = v;
                }
            }
            if (bpm < 50) bpm = 50;
            if (bpm > 200) bpm = 200;
            int colon = s.indexOf(':', dataIdx + 6);
            if (colon < 0) return false;
            int[] pos = new int[]{colon + 1};
            int[][] rows = parseDataArrays(s, pos);
            if (rows == null) return false;
            return apply(song, rows, bpm);
        }
        // Legacy: top-level array of 4 track arrays
        int[] pos = new int[]{0};
        int[][] rows = parseDataArrays(s, pos);
        if (rows == null) return false;
        return apply(song, rows, 80);
    }

    private static boolean apply(Song song, int[][] rows, int bpm) {
        int maxCols = 0;
        for (int r = 0; r < 4; r++) {
            if (rows[r].length > maxCols) maxCols = rows[r].length;
        }
        if (maxCols < 1) maxCols = 15;
        if (maxCols > Song.MAX_COLS) maxCols = Song.MAX_COLS;
        int editCols = maxCols < 15 ? 15 : maxCols;
        if (bpm < 50) bpm = 50;
        if (bpm > 200) bpm = 200;
        song.reset(editCols);
        song.bpm = bpm;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < rows[r].length && c < editCols; c++) {
                int v = rows[r][c];
                if (v < 0 || v > 32) v = 0;
                song.tile[r][c] = v;
            }
        }
        return true;
    }

    private static boolean isWs(char c) {
        return c == ' ' || c == '\t' || c == '\r' || c == '\n';
    }

    private static void skipWs(String s, int[] pos) {
        int p = pos[0];
        int len = s.length();
        while (p < len && isWs(s.charAt(p))) p++;
        pos[0] = p;
    }

    /** Returns Integer.MIN_VALUE on failure. */
    private static int parseJsonInt(String s, int[] pos) {
        skipWs(s, pos);
        int p = pos[0];
        int len = s.length();
        boolean neg = false;
        if (p < len && s.charAt(p) == '-') {
            neg = true;
            p++;
        }
        if (p >= len) return Integer.MIN_VALUE;
        char c = s.charAt(p);
        if (c < '0' || c > '9') return Integer.MIN_VALUE;
        int v = 0;
        while (p < len) {
            c = s.charAt(p);
            if (c < '0' || c > '9') break;
            v = v * 10 + (c - '0');
            if (v > 1000000) return Integer.MIN_VALUE;
            p++;
        }
        pos[0] = p;
        return neg ? -v : v;
    }

    private static int[][] parseDataArrays(String s, int[] pos) {
        skipWs(s, pos);
        if (pos[0] >= s.length() || s.charAt(pos[0]) != '[') return null;
        pos[0]++;
        int[][] rows = new int[4][];
        for (int r = 0; r < 4; r++) {
            skipWs(s, pos);
            if (pos[0] >= s.length() || s.charAt(pos[0]) != '[') return null;
            pos[0]++;
            int[] tmp = new int[Song.MAX_COLS];
            int n = 0;
            boolean closed = false;
            while (true) {
                skipWs(s, pos);
                if (pos[0] >= s.length()) return null;
                char ch = s.charAt(pos[0]);
                if (ch == ']') {
                    pos[0]++;
                    closed = true;
                    break;
                }
                int v = parseJsonInt(s, pos);
                if (v == Integer.MIN_VALUE) return null;
                if (n < tmp.length) tmp[n++] = v;
                skipWs(s, pos);
                if (pos[0] >= s.length()) return null;
                ch = s.charAt(pos[0]);
                if (ch == ',') {
                    pos[0]++;
                    continue;
                }
                if (ch == ']') {
                    pos[0]++;
                    closed = true;
                    break;
                }
                return null;
            }
            if (!closed) return null;
            rows[r] = new int[n];
            System.arraycopy(tmp, 0, rows[r], 0, n);
            skipWs(s, pos);
            if (r < 3) {
                if (pos[0] >= s.length() || s.charAt(pos[0]) != ',') return null;
                pos[0]++;
            }
        }
        return rows;
    }
}
