import com.musicdj.LoopBank;
import com.musicdj.MdjCodec;
import com.musicdj.MidiUtil;
import com.musicdj.Song;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;

/**
 * Desktop verification (after j2me/build.bat): loads the four loop banks and the demo from res/,
 * rebuilds the song MIDI with the J2ME core (MidiUtil) and compares it byte-for-byte with the
 * original MusicDJ Demo.mid from the phone firmware.
 */
public class TestExport {
    private static byte[] read(String path) throws Exception {
        FileInputStream in = new FileInputStream(path);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        LoopBank[] banks = new LoopBank[4];
        String[] names = {"DRUMS.MID", "BASS.MID", "COMP.MID", "ACC.MID"};
        for (int i = 0; i < 4; i++) {
            banks[i] = new LoopBank();
            if (!banks[i].load(read("res/" + names[i]))) {
                System.out.println("FAIL: cannot load " + names[i]);
                System.exit(1);
            }
        }
        byte[] demo = read("res/MusicDJ Demo.mid");
        MidiUtil.Parsed pm = MidiUtil.parse(demo);
        if (pm == null || pm.sem1 == null) {
            System.out.println("FAIL: cannot parse MusicDJ Demo.mid");
            System.exit(1);
        }
        Song song = new Song();
        int cols = MidiUtil.loadSem1Into(song, pm.sem1);
        song.bpm = MidiUtil.tempoFromParsed(pm);
        byte[] out = MidiUtil.buildSongMidi(song, banks);
        boolean equal = out != null && java.util.Arrays.equals(out, demo);
        System.out.println("cols=" + cols + " bpm=" + song.bpm + " out=" +
                (out == null ? 0 : out.length) + " orig=" + demo.length +
                (equal ? " BYTE-IDENTICAL" : " DIFFERENT"));
        if (!equal) {
            if (out != null && out.length == demo.length) {
                for (int i = 0; i < out.length; i++) {
                    if (out[i] != demo[i]) {
                        System.out.println("first diff at " + i + " out=" + (out[i] & 255) +
                                " orig=" + (demo[i] & 255));
                        break;
                    }
                }
            }
            System.exit(1);
        }
        byte[] mdj = MdjCodec.toBytes(song);
        Song song2 = new Song();
        if (!MdjCodec.fromBytes(mdj, song2) || !java.util.Arrays.equals(MdjCodec.toBytes(song2), mdj)) {
            System.out.println("FAIL: .mdj roundtrip");
            System.exit(1);
        }
        System.out.println("mdj roundtrip: OK (" + mdj.length + " bytes)");
        // Plain SMF (no SEM1) used by "Plain MIDI" / "3D Rally style" playback modes
        byte[] plain = MidiUtil.buildSongMidi(song, banks, false);
        String plainText = plain == null ? "" : new String(plain, "ISO-8859-1");
        MidiUtil.Parsed plainParsed = MidiUtil.parse(plain);
        if (plain == null || plainText.indexOf("SEM1") >= 0 || plainParsed == null ||
                plainParsed.sem1 != null || plainParsed.tracks.length != pm.tracks.length) {
            System.out.println("FAIL: plain MIDI (no SEM1)");
            System.exit(1);
        }
        System.out.println("plain MIDI (no SEM1): OK (" + plain.length + " bytes, " +
                plainParsed.tracks.length + " tracks)");
    }
}
