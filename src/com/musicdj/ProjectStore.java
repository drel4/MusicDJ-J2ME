package com.musicdj;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import javax.microedition.rms.InvalidRecordIDException;
import javax.microedition.rms.RecordStore;

/**
 * RMS storage for the autosave session (binary MDJ1 blob) plus reusable encode/decode helpers.
 * File-based Save/Load (.mdj) uses the JSON MdjCodec instead; the binary format is kept for
 * RMS autosave and as a fallback when loading legacy binary .mdj files.
 */
public class ProjectStore {
    private static final String RS_NAME = "MusicDJ";
    private static final String RS_LOOP = "MusicDJLoop";
    private static final int MAGIC = 0x4d444a31; // "MDJ1"

    public static final int SLOT_AUTOSAVE = 1;
    public static final int SLOT_MANUAL = 2;

    /** Serializes a song into the compact binary MDJ1 format. */
    public static byte[] encode(Song song, boolean loop) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(300);
            DataOutputStream dos = new DataOutputStream(bos);
            dos.writeInt(MAGIC);
            dos.writeInt(song.bpm);
            dos.writeInt(song.cols);
            dos.writeByte(loop ? 1 : 0);
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < song.cols; c++) {
                    dos.writeByte(song.tile[r][c] & 0xff);
                }
            }
            dos.flush();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Parses a binary MDJ1 blob into song. bpm/cols/tiles are restored; loopOut[0] gets loop flag. */
    public static boolean decodeBytes(byte[] data, Song song, boolean[] loopOut) {
        try {
            if (data == null || data.length < 13) return false;
            DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
            int magic = dis.readInt();
            if (magic != MAGIC) return false;
            int bpm = dis.readInt();
            int cols = dis.readInt();
            int lp = dis.readUnsignedByte();
            if (cols < 1 || cols > Song.MAX_COLS) return false;
            if (bpm < 50) bpm = 50;
            if (bpm > 200) bpm = 200;
            if (data.length < 13 + cols * 4) return false;
            song.reset(cols);
            song.bpm = bpm;
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < cols; c++) {
                    int v = dis.readUnsignedByte();
                    if (v > 32) v = 0;
                    song.tile[r][c] = v;
                }
            }
            if (loopOut != null && loopOut.length > 0) loopOut[0] = (lp != 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Loop toggle (Menu -> Loop) is stored separately from Settings; default is OFF. */
    public static boolean loadLoopPref() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_LOOP, false);
            if (rs.getNumRecords() >= 1) {
                byte[] data = rs.getRecord(1);
                if (data != null && data.length >= 1) return (data[0] & 0xff) != 0;
            }
        } catch (Throwable t) {
            // default OFF
        } finally {
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
        return false;
    }

    public static void saveLoopPref(boolean loop) {
        RecordStore rs = null;
        try {
            byte[] data = new byte[]{(byte) (loop ? 1 : 0)};
            rs = RecordStore.openRecordStore(RS_LOOP, true);
            if (rs.getNumRecords() >= 1) {
                try {
                    rs.setRecord(1, data, 0, 1);
                } catch (InvalidRecordIDException e) {
                    rs.addRecord(data, 0, 1);
                }
            } else {
                rs.addRecord(data, 0, 1);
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

    public static boolean save(int id, Song song, boolean loop) {
        RecordStore rs = null;
        try {
            byte[] data = encode(song, loop);
            if (data == null) return false;
            rs = RecordStore.openRecordStore(RS_NAME, true);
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
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (rs != null) {
                try {
                    rs.closeRecordStore();
                } catch (Throwable t) {
                }
            }
        }
    }

    public static boolean load(int id, Song song, boolean[] loopOut) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_NAME, false);
            if (rs.getNumRecords() < id) return false;
            byte[] data = rs.getRecord(id);
            return decodeBytes(data, song, loopOut);
        } catch (Throwable t) {
            return false;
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
