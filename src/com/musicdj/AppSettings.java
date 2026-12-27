package com.musicdj;

import javax.microedition.rms.InvalidRecordIDException;
import javax.microedition.rms.RecordStore;

/**
 * Persistent application settings (RMS "MusicDJSet2", record 1: 4 bytes):
 *   startWith, language, volumeLevel (1..10), swapPlaySelect.
 * Loop is NOT stored here (it lives in Menu -> Loop, RMS MusicDJLoop via ProjectStore).
 */
public class AppSettings {
    public static final int START_LAST_SESSION = 0;
    public static final int START_DEMO_SONG = 1;
    public static final int START_NEW_SONG = 2;

    public static final int VOLUME_LEVELS = 10;

    private static final String RS_NAME = "MusicDJSet2";

    public int startWith = START_LAST_SESSION;
    public int language = L.ENGLISH;
    public int volumeLevel = VOLUME_LEVELS; // 1..10, default max
    public boolean swapPlaySelect = false;

    public int volumePercent() {
        int lv = volumeLevel;
        if (lv < 1) lv = 1;
        if (lv > VOLUME_LEVELS) lv = VOLUME_LEVELS;
        return lv * 100 / VOLUME_LEVELS;
    }

    public static AppSettings load() {
        AppSettings s = new AppSettings();
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_NAME, false);
            if (rs.getNumRecords() >= 1) {
                byte[] data = rs.getRecord(1);
                if (data != null && data.length >= 4) {
                    int a = data[0] & 0xff;
                    int lang = data[1] & 0xff;
                    int vol = data[2] & 0xff;
                    int sw = data[3] & 0xff;
                    if (a >= 0 && a <= START_NEW_SONG) s.startWith = a;
                    if (lang == L.ENGLISH || lang == L.RUSSIAN) s.language = lang;
                    if (vol >= 1 && vol <= VOLUME_LEVELS) s.volumeLevel = vol;
                    s.swapPlaySelect = (sw != 0);
                }
            }
        } catch (Throwable t) {
            // defaults
        } finally {
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
        return s;
    }

    public void save() {
        RecordStore rs = null;
        try {
            byte[] data = new byte[]{
                (byte) startWith,
                (byte) language,
                (byte) volumeLevel,
                (byte) (swapPlaySelect ? 1 : 0)
            };
            rs = RecordStore.openRecordStore(RS_NAME, true);
            if (rs.getNumRecords() >= 1) {
                try {
                    rs.setRecord(1, data, 0, data.length);
                } catch (InvalidRecordIDException e) {
                    rs.addRecord(data, 0, data.length);
                }
            } else {
                rs.addRecord(data, 0, data.length);
            }
        } catch (Throwable t) {
            // ignore storage errors
        } finally {
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
    }
}
