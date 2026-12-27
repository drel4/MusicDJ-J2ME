package com.musicdj;

import javax.microedition.rms.InvalidRecordIDException;
import javax.microedition.rms.RecordStore;

/**
 * Persistent application settings (RMS "MusicDJSet"):
 *  record 1 = 2 bytes: startWith, midiMode
 *  record 2 = 1 byte:  swapPlaySelect (Settings -> "Swap play and select actions")
 * Loop is NOT stored here (it lives in Menu -> Loop, RMS MusicDJLoop via ProjectStore).
 */
public class AppSettings {
    public static final int START_LAST_SESSION = 0;
    public static final int START_DEMO_SONG = 1;
    public static final int START_NEW_SONG = 2;

    public static final int MIDI_MUSICDJ = 0; // playback MIDI with SEM1 chunk (also the export format)
    public static final int MIDI_PLAIN = 1;   // playback MIDI without SEM1 chunk (plain SMF)

    public static final String[] START_LABELS = {"Last session", "Demo song", "New song"};
    public static final String[] MIDI_LABELS = {"MusicDJ (SEM1)", "Plain MIDI"};

    private static final String RS_NAME = "MusicDJSet";

    public int startWith = START_LAST_SESSION;
    public int midiMode = MIDI_MUSICDJ;
    public boolean swapPlaySelect = false;

    public static AppSettings load() {
        AppSettings s = new AppSettings();
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_NAME, false);
            if (rs.getNumRecords() >= 1) {
                byte[] data = rs.getRecord(1);
                if (data != null && data.length >= 2) {
                    int a = data[0] & 0xff;
                    int b = data[1] & 0xff;
                    if (a >= 0 && a <= START_NEW_SONG) s.startWith = a;
                    if (b >= 0 && b <= MIDI_PLAIN) s.midiMode = b;
                    else if (b > MIDI_PLAIN) s.midiMode = MIDI_PLAIN;
                }
            }
            if (rs.getNumRecords() >= 2) {
                byte[] d2 = rs.getRecord(2);
                if (d2 != null && d2.length >= 1) s.swapPlaySelect = ((d2[0] & 0xff) != 0);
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
            rs = RecordStore.openRecordStore(RS_NAME, true);
            writeRecord(rs, 1, new byte[]{(byte) startWith, (byte) midiMode});
            writeRecord(rs, 2, new byte[]{(byte) (swapPlaySelect ? 1 : 0)});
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

    private static void writeRecord(RecordStore rs, int id, byte[] data) throws Exception {
        int num = rs.getNumRecords();
        if (num >= id) {
            try {
                rs.setRecord(id, data, 0, data.length);
            } catch (InvalidRecordIDException e) {
                rs.addRecord(data, 0, data.length);
            }
        } else {
            for (int i = num + 1; i <= id; i++) {
                if (i == id) rs.addRecord(data, 0, data.length);
                else rs.addRecord(new byte[]{0}, 0, 1);
            }
        }
    }
}
