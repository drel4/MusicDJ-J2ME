package com.musicdj;

import java.io.ByteArrayOutputStream;
import java.util.Vector;

/**
 * Standard MIDI File (SMF) parser/writer plus MusicDJ SEM0/SEM1 support.
 * Written for CLDC 1.1 / MIDP 2.0 (no floating point, Java 1.3 syntax).
 */
public class MidiUtil {
    public static final int PPQ = 192;
    public static final int TICKS_PER_BAR = 768;
    public static final int MAX_BLOCKS = 32;
    public static final int MAX_LAYERS = 3;

    public static class Event {
        public int tick;
        public int status;
        public byte[] data;

        public Event(int tick, int status, byte[] data) {
            this.tick = tick;
            this.status = status;
            this.data = data;
        }
    }

    public static class Track {
        public String name = "";
        public Vector events = new Vector();
        public int lastTick = 0;
    }

    public static class Parsed {
        public int format;
        public int numTracks;
        public int division;
        public Track[] tracks;
        public byte[] sem0;
        public byte[] sem1;
    }

    private static int u(byte b) {
        return b & 0xff;
    }

    private static int readIntBE(byte[] b, int off) {
        return (u(b[off]) << 24) | (u(b[off + 1]) << 16) | (u(b[off + 2]) << 8) | u(b[off + 3]);
    }

    private static int readShortBE(byte[] b, int off) {
        return (u(b[off]) << 8) | u(b[off + 1]);
    }

    private static String tagAt(byte[] b, int off) {
        return "" + (char) u(b[off]) + (char) u(b[off + 1]) +
                (char) u(b[off + 2]) + (char) u(b[off + 3]);
    }

    private static byte[] copyBytes(byte[] src, int off, int len) {
        byte[] d = new byte[len];
        System.arraycopy(src, off, d, 0, len);
        return d;
    }

    private static String ascii(byte[] b, int off, int len) {
        StringBuffer sb = new StringBuffer(len);
        for (int i = 0; i < len; i++) {
            int c = u(b[off + i]);
            if (c >= 32 && c < 127) sb.append((char) c);
        }
        return sb.toString();
    }

    /** Reads an SMF variable-length quantity; pos[0] is updated. Returns -1 on error. */
    private static int readVlq(byte[] d, int end, int[] pos) {
        int v = 0;
        for (int i = 0; i < 4; i++) {
            if (pos[0] >= end) return -1;
            int c = u(d[pos[0]++]);
            v = (v << 7) | (c & 0x7f);
            if ((c & 0x80) == 0) return v;
        }
        return -1;
    }

    private static Track parseTrack(byte[] b, int off, int len) {
        Track tr = new Track();
        int end = off + len;
        int[] pos = new int[1];
        pos[0] = off;
        int absTick = 0;
        int running = 0;
        while (pos[0] < end) {
            int delta = readVlq(b, end, pos);
            if (delta < 0) break;
            absTick += delta;
            if (pos[0] >= end) break;
            int st = u(b[pos[0]++]);
            if (st < 0x80) {
                if (running == 0) break;
                pos[0]--;
                st = running;
            } else {
                running = st;
            }
            if (st == 0xff) {
                if (pos[0] >= end) break;
                int type = u(b[pos[0]++]);
                int mlen = readVlq(b, end, pos);
                if (mlen < 0 || pos[0] + mlen > end) break;
                if (type == 0x2f) break; // end of track
                byte[] data = new byte[1 + mlen];
                data[0] = (byte) type;
                System.arraycopy(b, pos[0], data, 1, mlen);
                if (type == 0x03 && tr.name.length() == 0) tr.name = ascii(b, pos[0], mlen);
                pos[0] += mlen;
                tr.events.addElement(new Event(absTick, 0xff, data));
                if (absTick > tr.lastTick) tr.lastTick = absTick;
            } else if (st == 0xf0 || st == 0xf7) {
                int slen = readVlq(b, end, pos);
                if (slen < 0 || pos[0] + slen > end) break;
                byte[] data = copyBytes(b, pos[0], slen);
                pos[0] += slen;
                tr.events.addElement(new Event(absTick, st, data));
                running = 0;
                if (absTick > tr.lastTick) tr.lastTick = absTick;
            } else {
                int hi = st & 0xf0;
                int n = (hi == 0xc0 || hi == 0xd0) ? 1 : 2;
                if (pos[0] + n > end) break;
                byte[] data = copyBytes(b, pos[0], n);
                pos[0] += n;
                tr.events.addElement(new Event(absTick, st, data));
                if (absTick > tr.lastTick) tr.lastTick = absTick;
            }
        }
        return tr;
    }

    public static Parsed parse(byte[] b) {
        if (b == null || b.length < 14) return null;
        if (!"MThd".equals(tagAt(b, 0))) return null;
        Parsed pm = new Parsed();
        int hlen = readIntBE(b, 4);
        if (hlen < 6 || 8 + hlen > b.length) return null;
        pm.format = readShortBE(b, 8);
        pm.numTracks = readShortBE(b, 10);
        pm.division = readShortBE(b, 12);
        Vector trks = new Vector();
        int pos = 8 + hlen;
        while (pos + 8 <= b.length) {
            String id = tagAt(b, pos);
            int clen = readIntBE(b, pos + 4);
            pos += 8;
            if (clen < 0 || pos + clen > b.length) break;
            if ("MTrk".equals(id)) {
                trks.addElement(parseTrack(b, pos, clen));
            } else if ("SEM0".equals(id)) {
                pm.sem0 = copyBytes(b, pos, clen);
            } else if ("SEM1".equals(id)) {
                pm.sem1 = copyBytes(b, pos, clen);
            }
            pos += clen;
        }
        pm.tracks = new Track[trks.size()];
        for (int i = 0; i < pm.tracks.length; i++) pm.tracks[i] = (Track) trks.elementAt(i);
        return pm;
    }

    public static int tempoFromParsed(Parsed pm) {
        if (pm == null || pm.tracks == null || pm.tracks.length == 0) return 80;
        Track c = pm.tracks[0];
        for (int i = 0; i < c.events.size(); i++) {
            Event e = (Event) c.events.elementAt(i);
            if (e.status == 0xff && e.data != null && e.data.length >= 4 && u(e.data[0]) == 0x51) {
                int tempo = (u(e.data[1]) << 16) | (u(e.data[2]) << 8) | u(e.data[3]);
                if (tempo > 0) {
                    int bpm = (int) ((60000000L + tempo / 2) / tempo);
                    if (bpm < 50) bpm = 50;
                    if (bpm > 200) bpm = 200;
                    return bpm;
                }
            }
        }
        return 80;
    }

    /** Loads raw SEM1 pairs into song tiles. Returns number of columns decoded, or 0 on failure. */
    public static int loadSem1Into(Song song, byte[] payload) {
        if (payload == null || payload.length < 3) return 0;
        int end = payload.length - 2; // strip CRC
        int pos = 0;
        int[][] data = new int[4][];
        for (int inst = 0; inst < 4; inst++) {
            int[] tmp = new int[256];
            int n = 0;
            while (pos < end) {
                int v = u(payload[pos]);
                if (v == 0xff) {
                    pos++;
                    break;
                }
                if (pos + 1 >= end) {
                    pos = end;
                    break;
                }
                int sample = u(payload[pos]);
                pos += 2; // sample + category
                if (sample > MAX_BLOCKS) sample = 0;
                if (n < tmp.length) tmp[n++] = sample;
            }
            data[inst] = new int[n];
            System.arraycopy(tmp, 0, data[inst], 0, n);
        }
        int maxCols = 0;
        for (int i = 0; i < 4; i++) if (data[i].length > maxCols) maxCols = data[i].length;
        if (maxCols < 1) return 0;
        if (maxCols > Song.MAX_COLS) maxCols = Song.MAX_COLS;
        int editCols = maxCols < 15 ? 15 : maxCols;
        song.reset(editCols);
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < data[r].length && c < Song.MAX_COLS; c++) {
                song.tile[r][c] = data[r][c];
            }
        }
        return maxCols;
    }

    // ------------------------------------------------------------------ writer
    private static void writeIntBE(ByteArrayOutputStream o, int v) {
        o.write((v >>> 24) & 0xff);
        o.write((v >>> 16) & 0xff);
        o.write((v >>> 8) & 0xff);
        o.write(v & 0xff);
    }

    private static void writeShortBE(ByteArrayOutputStream o, int v) {
        o.write((v >>> 8) & 0xff);
        o.write(v & 0xff);
    }

    private static void writeTag(ByteArrayOutputStream o, String tag) {
        for (int i = 0; i < 4; i++) o.write(tag.charAt(i) & 0xff);
    }

    private static void writeVlq(ByteArrayOutputStream o, int v) {
        if (v < 0) v = 0;
        int[] buf = new int[5];
        int n = 0;
        buf[n++] = v & 0x7f;
        v >>>= 7;
        while (v != 0) {
            buf[n++] = (v & 0x7f) | 0x80;
            v >>>= 7;
        }
        for (int i = n - 1; i >= 0; i--) o.write(buf[i]);
    }

    private static void encodeEvent(ByteArrayOutputStream body, Event ev, int[] running) {
        int st = ev.status;
        if (st == 0xff) {
            if (ev.data == null || ev.data.length < 1) return;
            body.write(0xff);
            body.write(ev.data[0] & 0xff);
            writeVlq(body, ev.data.length - 1);
            body.write(ev.data, 1, ev.data.length - 1);
            running[0] = 0;
        } else if (st == 0xf0 || st == 0xf7) {
            body.write(st);
            if (ev.data != null) {
                writeVlq(body, ev.data.length);
                body.write(ev.data, 0, ev.data.length);
            } else {
                writeVlq(body, 0);
            }
            running[0] = 0;
        } else {
            if (st != running[0]) {
                body.write(st);
                running[0] = st;
            }
            if (ev.data != null) body.write(ev.data, 0, ev.data.length);
        }
    }

    private static byte[] meta(int type, int[] payload) {
        byte[] d = new byte[1 + payload.length];
        d[0] = (byte) type;
        for (int i = 0; i < payload.length; i++) d[i + 1] = (byte) payload[i];
        return d;
    }

    private static int maxLayersUsed(Song song, LoopBank[] banks, int inst) {
        int m = 0;
        for (int c = 0; c < song.cols; c++) {
            int s = song.tile[inst][c];
            if (s >= 1 && s <= MAX_BLOCKS) {
                int l = banks[inst].blockUsed[s - 1];
                if (l > m) m = l;
            }
        }
        return m;
    }

    /**
     * Builds a format-1 MIDI file with MusicDJ SEM1 chunk and layer tracks.
     * A demo song exported through this method is byte-identical to the phone's file.
     */
    public static byte[] buildSongMidi(Song song, LoopBank[] banks) {
        return buildSongMidi(song, banks, true);
    }

    /**
     * Same as buildSongMidi(song, banks), but SEM1 can be omitted. Without SEM1 the result is a
     * plain format-1 SMF (no unknown chunks before the first MTrk), useful on phones whose
     * audio/midi player does not skip extra chunks.
     */
    public static byte[] buildSongMidi(Song song, LoopBank[] banks, boolean includeSem1) {
        int bpm = song.bpm;
        if (bpm < 50) bpm = 50;
        if (bpm > 200) bpm = 200;
        int len = song.trimmedLength();
        if (len <= 0) return null;

        int maxLayers0 = maxLayersUsed(song, banks, 0);
        int maxLayers1 = maxLayersUsed(song, banks, 1);
        int maxLayers2 = maxLayersUsed(song, banks, 2);
        int maxLayers3 = maxLayersUsed(song, banks, 3);
        int numTracks = 1 + maxLayers0 + maxLayers1 + maxLayers2 + maxLayers3;

        ByteArrayOutputStream out = new ByteArrayOutputStream(2048);
        // MThd
        writeTag(out, "MThd");
        writeIntBE(out, 6);
        writeShortBE(out, 1);
        writeShortBE(out, numTracks);
        writeShortBE(out, PPQ);

        // SEM1 chunk (optional for playback compatibility; always included in Save Song)
        if (includeSem1) {
            ByteArrayOutputStream sd = new ByteArrayOutputStream(len * 8 + 8);
            for (int inst = 0; inst < 4; inst++) {
                for (int c = 0; c < len; c++) {
                    int s = song.tile[inst][c];
                    if (s < 0 || s > MAX_BLOCKS) s = 0;
                    int cat = s > 0 ? (s - 1) / 8 : 0;
                    sd.write(s);
                    sd.write(cat);
                }
                sd.write(0xff);
            }
            byte[] sdBytes = sd.toByteArray();
            ByteArrayOutputStream semAll = new ByteArrayOutputStream(sdBytes.length + 8);
            writeTag(semAll, "SEM1");
            writeIntBE(semAll, sdBytes.length + 2);
            semAll.write(sdBytes, 0, sdBytes.length);
            byte[] semForCrc = semAll.toByteArray();
            int crc = crc16(semForCrc);
            out.write(semForCrc, 0, semForCrc.length);
            writeShortBE(out, crc);
        }

        // Conductor track
        ByteArrayOutputStream condBody = new ByteArrayOutputStream();
        int[] run = new int[1];
        run[0] = 0;
        int tempo = 60000000 / bpm;
        writeVlq(condBody, 0);
        encodeEvent(condBody, new Event(0, 0xff, meta(0x58, new int[]{4, 2, 24, 8})), run);
        writeVlq(condBody, 0);
        encodeEvent(condBody, new Event(0, 0xff, meta(0x59, new int[]{0, 0})), run);
        writeVlq(condBody, 0);
        encodeEvent(condBody, new Event(0, 0xff, meta(0x51, new int[]{
                (tempo >>> 16) & 0xff, (tempo >>> 8) & 0xff, tempo & 0xff})), run);
        writeVlq(condBody, 0);
        encodeEvent(condBody, new Event(0, 0xff, meta(0x2f, new int[0])), run);
        writeTag(out, "MTrk");
        writeIntBE(out, condBody.size());
        byte[] cb = condBody.toByteArray();
        out.write(cb, 0, cb.length);

        // Instrument layer tracks
        int[] maxLayers = new int[]{maxLayers0, maxLayers1, maxLayers2, maxLayers3};
        for (int inst = 0; inst < 4; inst++) {
            for (int layer = 0; layer < maxLayers[inst]; layer++) {
                Track tr = new Track();
                for (int col = 0; col < len; col++) {
                    int s = song.tile[inst][col];
                    if (s < 1 || s > MAX_BLOCKS) continue;
                    LoopBank bank = banks[inst];
                    if (layer >= bank.blockUsed[s - 1]) continue;
                    int ti = bank.blockStart[s - 1] + layer;
                    if (ti < 0 || ti >= bank.tracks.length) continue;
                    Track src = bank.tracks[ti];
                    int base = col * TICKS_PER_BAR;
                    for (int k = 0; k < src.events.size(); k++) {
                        Event e = (Event) src.events.elementAt(k);
                        int nt = e.tick + base;
                        tr.events.addElement(new Event(nt, e.status, e.data));
                        if (nt > tr.lastTick) tr.lastTick = nt;
                    }
                }
                ByteArrayOutputStream body = new ByteArrayOutputStream(tr.events.size() * 4 + 8);
                int prev = 0;
                int last = 0;
                run[0] = 0;
                for (int k = 0; k < tr.events.size(); k++) {
                    Event e = (Event) tr.events.elementAt(k);
                    int delta = e.tick - prev;
                    if (delta < 0) delta = 0;
                    writeVlq(body, delta);
                    encodeEvent(body, e, run);
                    prev = e.tick;
                    if (e.tick > last) last = e.tick;
                }
                if (tr.lastTick > last) last = tr.lastTick;
                int d = last - prev;
                if (d < 0) d = 0;
                writeVlq(body, d);
                body.write(0xff);
                body.write(0x2f);
                body.write(0x00);
                writeTag(out, "MTrk");
                writeIntBE(out, body.size());
                byte[] bb = body.toByteArray();
                out.write(bb, 0, bb.length);
            }
        }
        return out.toByteArray();
    }

    private static int crc16(byte[] data) {
        int crc = 0;
        for (int i = 0; i < data.length; i++) {
            crc ^= (data[i] & 0xff);
            for (int j = 0; j < 8; j++) {
                if ((crc & 1) != 0) crc = (crc >>> 1) ^ 0xa001;
                else crc >>>= 1;
            }
        }
        return crc & 0xffff;
    }
}
