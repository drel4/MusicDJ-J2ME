package com.musicdj;

/**
 * Factory isolates the optional MMAPI classes (JSR-135) so the MIDlet can still
 * run (without sound) on a device that does not include them.
 */
public class PlayerFactory {
    public static PlayerApi create() {
        return new SoundPlayer();
    }
}
