package com.musicdj;

import java.io.ByteArrayInputStream;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.control.VolumeControl;

/**
 * Plays plain MIDI through the phone's/emulator's "audio/midi" MMAPI player.
 * Playback always uses plain SMF (no SEM1 chunk); Save Song writes full MusicDJ MIDI with SEM1.
 * Volume comes from Settings -> Volume (5 levels, mapped to 20..100%).
 */
public class SoundPlayer implements PlayerApi {
    private Player player;

    public boolean play(byte[] midi, int volumePercent) {
        stop();
        if (midi == null) return false;
        try {
            player = Manager.createPlayer(new ByteArrayInputStream(midi), "audio/midi");
            player.realize();
            player.prefetch();
            try {
                VolumeControl vc = (VolumeControl) player.getControl("VolumeControl");
                if (vc != null) vc.setLevel(volumePercent);
            } catch (Throwable t) {
            }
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
