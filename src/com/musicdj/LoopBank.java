package com.musicdj;

/** One MusicDJ loop bank (DRUMS.MID / BASS.MID / COMP.MID / ACC.MID). */
public class LoopBank {
    public MidiUtil.Track conductor;
    public MidiUtil.Track[] tracks; // instrument pattern tracks (conductor excluded)

    public int[] recStart = new int[32];
    public int[] recFamily = new int[32];
    public int[] recCategory = new int[32];
    public int[] recLayers = new int[32];

    public int[] blockStart = new int[32];
    public int[] blockLayers = new int[32];
    public int[] blockUsed = new int[32];
    public int[] blockFamily = new int[32];
    public int[] blockCategory = new int[32];

    public boolean load(byte[] bytes) {
        MidiUtil.Parsed pm = MidiUtil.parse(bytes);
        if (pm == null || pm.sem0 == null || pm.sem0.length < 160 || pm.tracks.length == 0) return false;
        conductor = pm.tracks[0];
        tracks = new MidiUtil.Track[pm.tracks.length - 1];
        for (int i = 0; i < tracks.length; i++) tracks[i] = pm.tracks[i + 1];

        for (int i = 0; i < 32; i++) {
            recFamily[i] = pm.sem0[i * 5] & 0xff;
            recCategory[i] = pm.sem0[i * 5 + 1] & 0xff;
            recLayers[i] = pm.sem0[i * 5 + 2] & 0xff;
            recStart[i] = pm.sem0[i * 5 + 4] & 0xff;
        }
        // Note: all 32 records must be parsed before computing layers, because a block's
        // layer count is (start of next block - start of this block).
        for (int i = 0; i < 32; i++) {
            int start = recStart[i]; // 1-based MTrk index, conductor is track 0
            int end = (i + 1 < 32) ? recStart[i + 1] : pm.tracks.length;
            int st = start - 1;
            if (st < 0) st = 0;
            if (st > tracks.length) st = tracks.length;
            int layers = end - start;
            if (layers < 0) layers = 0;
            if (st + layers > tracks.length) layers = tracks.length - st;
            if (layers == 0 && st < tracks.length) layers = 1;
            blockStart[i] = st;
            blockLayers[i] = layers;
            blockUsed[i] = layers > MidiUtil.MAX_LAYERS ? MidiUtil.MAX_LAYERS : layers;
            blockFamily[i] = recFamily[i];
            blockCategory[i] = recCategory[i];
        }
        return true;
    }

    public int noteCount(int blockId) {
        if (blockId < 1 || blockId > 32) return 0;
        int total = 0;
        int st = blockStart[blockId - 1];
        int used = blockUsed[blockId - 1];
        for (int l = 0; l < used; l++) {
            int ti = st + l;
            if (ti < 0 || ti >= tracks.length) continue;
            MidiUtil.Track tr = tracks[ti];
            for (int k = 0; k < tr.events.size(); k++) {
                MidiUtil.Event e = (MidiUtil.Event) tr.events.elementAt(k);
                if ((e.status & 0xf0) == 0x90 && e.data != null && e.data.length >= 2 &&
                        (e.data[1] & 0xff) > 0) {
                    total++;
                }
            }
        }
        return total;
    }
}
