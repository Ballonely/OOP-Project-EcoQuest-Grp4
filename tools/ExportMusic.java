import com.ecoquest.ui.MusicPlayer;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Developer tool: renders every background-music loop that MusicPlayer composes in code and saves
 * it as an MP3 file in assets/music/ (for example assets/music/residential.mp3). The game plays
 * these files, and only synthesizes a track itself when its file is missing or unreadable, so
 * re-run this tool after changing a song in MusicPlayer.
 *
 * Needs ffmpeg on the PATH (with the libmp3lame encoder). After saving each file the tool decodes
 * it again the way the game does and checks that the loop has the same length as the original
 * and lines up with it, so it repeats with no gap or click.
 *
 * Usage (from the project root, after run.bat has compiled the game into bin/):
 *   javac -cp "bin;lib/jlayer-1.0.1.jar" -d tools/out tools/ExportMusic.java
 *   java -cp "bin;tools/out;lib/jlayer-1.0.1.jar" ExportMusic
 */
public class ExportMusic {
    private static final int RATE = 22_050;
    private static final String BITRATE = "128k";

    public static void main(String[] args) throws Exception {
        Method render = MusicPlayer.class.getDeclaredMethod("render", MusicPlayer.Track.class);
        render.setAccessible(true);
        Class<?> loopClass = Class.forName("com.ecoquest.ui.Mp3Loop");
        Method decode = loopClass.getDeclaredMethod("load", Path.class, int.class);
        decode.setAccessible(true);

        File outDir = new File("assets/music");
        if (!outDir.isDirectory() && !outDir.mkdirs()) throw new IllegalStateException("Cannot create " + outDir);

        boolean allGood = true;
        for (MusicPlayer.Track track : MusicPlayer.Track.values()) {
            short[] pcm = (short[]) render.invoke(null, track);
            File wav = File.createTempFile("ecoquest-" + track, ".wav");
            File mp3 = new File(outDir, MusicPlayer.fileName(track));
            try {
                writeWav(pcm, wav);
                encode(wav, mp3);
            } finally {
                Files.deleteIfExists(wav.toPath());
            }

            short[] back = (short[]) decode.invoke(null, mp3.toPath(), RATE);
            String check = verify(pcm, back);
            if (!check.startsWith("ok")) allGood = false;
            System.out.printf(Locale.ROOT, "%-14s %6.1fs  %5d KB  %s%n", track, pcm.length / (double) RATE,
                    (mp3.length() + 512) / 1024, check);
        }
        if (!allGood) {
            System.out.println("Some loops did not survive the round trip; see above.");
            System.exit(1);
        }
    }

    private static void writeWav(short[] pcm, File file) throws Exception {
        byte[] bytes = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) {
            bytes[i * 2] = (byte) pcm[i];
            bytes[i * 2 + 1] = (byte) (pcm[i] >> 8);
        }
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(bytes), format, pcm.length)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, file);
        }
    }

    private static void encode(File wav, File mp3) throws Exception {
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-i", wav.getPath(),
                "-codec:a", "libmp3lame", "-b:a", BITRATE, "-ar", String.valueOf(RATE), "-ac", "1",
                "-map_metadata", "-1", "-id3v2_version", "0", "-write_xing", "1", mp3.getPath())
                .inheritIO().start();
        if (p.waitFor() != 0) throw new IllegalStateException("ffmpeg failed for " + mp3);
    }

    /** Compares the decoded loop with the original: same length, and best alignment at offset 0. */
    private static String verify(short[] original, short[] decoded) {
        if (decoded == null) return "FAILED: could not decode";
        int bestLag = 0;
        double best = Double.NEGATIVE_INFINITY;
        int window = Math.min(original.length, decoded.length) - 4096;
        for (int lag = -1200; lag <= 1200; lag++) {
            double sum = 0;
            for (int i = 2048; i < window; i += 7) {
                int j = i + lag;
                if (j >= 0 && j < decoded.length) sum += (double) original[i] * decoded[j];
            }
            if (sum > best) {
                best = sum;
                bestLag = lag;
            }
        }
        if (decoded.length != original.length || bestLag != 0) {
            return String.format(Locale.ROOT, "FAILED: length %d vs %d, offset %d", decoded.length, original.length, bestLag);
        }
        return "ok";
    }
}
