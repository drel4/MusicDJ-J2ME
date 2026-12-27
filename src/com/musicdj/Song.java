package com.musicdj;

/** MusicDJ song model: 4 tracks x up to 64 bars. */
public class Song {
    public static final int MAX_COLS = 64;

    public int bpm;
    public int cols;
    public int[][] tile;

    public Song() {
        tile = new int[4][MAX_COLS];
        reset(15);
    }

    public void reset(int c) {
        if (c < 1) c = 1;
        if (c > MAX_COLS) c = MAX_COLS;
        bpm = 80;
        cols = c;
        clear();
    }

    public void clear() {
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < MAX_COLS; c++) tile[r][c] = 0;
        }
    }

    public int trimmedLength() {
        int longest = 0;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < cols; c++) {
                if (tile[r][c] != 0 && c + 1 > longest) longest = c + 1;
            }
        }
        return longest;
    }

    public Song duplicate() {
        Song s = new Song();
        s.bpm = bpm;
        s.cols = cols;
        for (int r = 0; r < 4; r++) {
            System.arraycopy(tile[r], 0, s.tile[r], 0, MAX_COLS);
        }
        return s;
    }

    public void copyFrom(Song o) {
        bpm = o.bpm;
        cols = o.cols;
        for (int r = 0; r < 4; r++) {
            System.arraycopy(o.tile[r], 0, tile[r], 0, MAX_COLS);
        }
    }
}
