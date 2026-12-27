package com.musicdj;

import java.io.ByteArrayInputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;

/**
 * Plays MIDI through the phone's/emulator's "audio/midi" MMAPI player.
 * The Settings -> MIDI Playback option only decides whether the MIDI bytes passed here contain
 * the SEM1 chunk (MusicDJ mode) or not (Plain MIDI mode); the parsing/saving/export code is
 * unaffected and Save Song always writes full MusicDJ MIDI with SEM1.
 */
public class SoundPlayer implements PlayerApi {
    private Player player;

    public boolean play(byte[] midi) {
        stop();
        if (midi == null) return false;
        try {
            player = Manager.createPlayer(new ByteArrayInputStream(midi), "audio/midi");
            player.realize();
            player.prefetch();
            player.start();
            return true;
        } catch (Throwable t) {
            stop();
            return false;
        }
    }

    public void stop() {
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable t) {
            }
            try {
                player.close();
            } catch (Throwable t) {
            }
            player = null;
        }
    }
}
