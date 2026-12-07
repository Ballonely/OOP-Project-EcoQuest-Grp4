package com.ecoquest.ui;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Loads an MP3 file as one seamless mono loop of 16-bit samples, using the JLayer decoder
 * (lib/jlayer-1.0.1.jar). MP3 encoding adds silence at both ends of the audio; this class reads
 * the encoder delay and padding from the file's LAME/Info header and cuts that silence off, so
 * the loop repeats with no gap.
 */
final class Mp3Loop {
    /** Samples of delay that the MP3 synthesis filter adds on top of the encoder delay. */
    static final int DECODER_DELAY = 529;

    private static final int[] BITRATES_V1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] BITRATES_V2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[][] RATES = {{11025, 12000, 8000}, {0, 0, 0}, {22050, 24000, 16000}, {44100, 48000, 32000}};

    private Mp3Loop() {
    }

    /**
     * Decodes {@code file}. Returns {@code null} when the file is missing, cannot be decoded, or
     * is not at {@code sampleRate} (the caller then falls back to another source).
     */
    static short[] load(Path file, int sampleRate) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return decode(Files.readAllBytes(file), sampleRate);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static short[] decode(byte[] data, int sampleRate) {
        int start = skipId3v2(data);
        int frame = findFrame(data, start);
        if (frame < 0) return null;

        // An Info/Xing frame holds the gapless data and no audio: read it, then decode past it.
        int[] gapless = readGapless(data, frame);
        int audioStart = gapless != null ? frame + frameLength(data, frame) : frame;

        short[] pcm = new short[1 << 16];
        int count = 0;
        Bitstream stream = new Bitstream(new ByteArrayInputStream(data, audioStart, data.length - audioStart));
        Decoder decoder = new Decoder();
        try {
            Header header;
            while ((header = stream.readFrame()) != null) {
                if (header.frequency() != sampleRate) return null;
                SampleBuffer out = (SampleBuffer) decoder.decodeFrame(header, stream);
                short[] buf = out.getBuffer();
                int channels = out.getChannelCount();
                int n = out.getBufferLength() / channels;
                if (count + n > pcm.length) pcm = Arrays.copyOf(pcm, Math.max(pcm.length * 2, count + n));
                for (int i = 0; i < n; i++) {
                    int sum = 0;
                    for (int c = 0; c < channels; c++) sum += buf[i * channels + c];
                    pcm[count++] = (short) (sum / channels);
                }
                stream.closeFrame();
            }
        } catch (Exception e) {
            return null;
        } finally {
            try {
                stream.close();
            } catch (Exception ignored) {
                // nothing to release beyond the in-memory stream
            }
        }

        int from = 0;
        int to = count;
        if (gapless != null) {
            from = gapless[0] + DECODER_DELAY;
            to = count - Math.max(0, gapless[1] - DECODER_DELAY);
        }
        if (from >= to) return null;
        return Arrays.copyOfRange(pcm, from, to);
    }

    private static int skipId3v2(byte[] d) {
        if (d.length >= 10 && d[0] == 'I' && d[1] == 'D' && d[2] == '3') {
            int size = (d[6] & 0x7F) << 21 | (d[7] & 0x7F) << 14 | (d[8] & 0x7F) << 7 | (d[9] & 0x7F);
            boolean footer = (d[5] & 0x10) != 0;
            return 10 + size + (footer ? 10 : 0);
        }
        return 0;
    }

    /** Offset of the first valid Layer III frame header at or after {@code from}, or -1. */
    private static int findFrame(byte[] d, int from) {
        for (int i = from; i + 4 <= d.length; i++) {
            if ((d[i] & 0xFF) == 0xFF && (d[i + 1] & 0xE0) == 0xE0 && frameLength(d, i) > 0) return i;
        }
        return -1;
    }

    /** Length in bytes of the Layer III frame starting at {@code i}, or -1 if the header is invalid. */
    private static int frameLength(byte[] d, int i) {
        int version = (d[i + 1] >> 3) & 3;          // 0 = MPEG-2.5, 2 = MPEG-2, 3 = MPEG-1
        int layer = (d[i + 1] >> 1) & 3;            // 1 = Layer III
        int bitrateIndex = (d[i + 2] >> 4) & 0xF;
        int rateIndex = (d[i + 2] >> 2) & 3;
        if (version == 1 || layer != 1 || bitrateIndex == 0 || bitrateIndex == 15 || rateIndex == 3) return -1;
        int padding = (d[i + 2] >> 1) & 1;
        int rate = RATES[version][rateIndex];
        if (version == 3) return 144_000 * BITRATES_V1[bitrateIndex] / rate + padding;
        return 72_000 * BITRATES_V2[bitrateIndex] / rate + padding;
    }

    /** {encoder delay, padding} from the LAME tag of an Info/Xing frame, or {@code null} if there is none. */
    private static int[] readGapless(byte[] d, int frame) {
        int version = (d[frame + 1] >> 3) & 3;
        boolean crc = (d[frame + 1] & 1) == 0;
        boolean mono = ((d[frame + 3] >> 6) & 3) == 3;
        int sideInfo = version == 3 ? (mono ? 17 : 32) : (mono ? 9 : 17);
        int tag = frame + 4 + (crc ? 2 : 0) + sideInfo;
        if (tag + 8 > d.length) return null;
        String id = new String(d, tag, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (!id.equals("Info") && !id.equals("Xing")) return null;

        int flags = (d[tag + 4] & 0xFF) << 24 | (d[tag + 5] & 0xFF) << 16 | (d[tag + 6] & 0xFF) << 8 | (d[tag + 7] & 0xFF);
        int lame = tag + 8;
        if ((flags & 1) != 0) lame += 4;            // frame count
        if ((flags & 2) != 0) lame += 4;            // byte count
        if ((flags & 4) != 0) lame += 100;          // seek table
        if ((flags & 8) != 0) lame += 4;            // quality
        // LAME tag: 9-byte encoder name, then 12 bytes of other fields, then 3 bytes of delay and padding.
        int at = lame + 21;
        if (at + 3 > d.length) return new int[]{0, 0};
        int delay = (d[at] & 0xFF) << 4 | (d[at + 1] & 0xFF) >> 4;
        int padding = (d[at + 1] & 0x0F) << 8 | (d[at + 2] & 0xFF);
        return new int[]{delay, padding};
    }
}
