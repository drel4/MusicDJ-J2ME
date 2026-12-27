package com.musicdj;

/** Minimal audio-player API used by the MIDlet (kept free of MMAPI types). */
public interface PlayerApi {
    /**
     * @param midi playback MIDI bytes (plain SMF without SEM1 in this app)
     * @param volumePercent volume 0..100 (from Settings -> Volume, 5 levels)
     */
    boolean play(byte[] midi, int volumePercent);

    void stop();
}
