package com.musicdj;

/** Minimal audio-player API used by the MIDlet (kept free of MMAPI types). */
public interface PlayerApi {
    boolean play(byte[] midi);

    void stop();
}
