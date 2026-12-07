package com.ecoquest.ui;

import com.ecoquest.util.SettingsStore;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tiny chiptune synthesizer for the game's sound effects. Tones are generated in code
 * (no audio files) and played on a background thread so the UI never blocks.
 * Fails silently when no audio device is available.
 *
 * <p>Sounds are built in floating point and played as 16-bit audio. Every tone fades in and out
 * (no clicks), square and saw waves are band-limited (less harsh fizz), noise is softened, and a
 * small room echo plus a soft limiter round off the finished sound.
 */
public final class SoundFx {
    public enum Sound {
        BLIP, TAB, COIN, FANFARE, ERROR,
        // Level 1 Trash Monster boss
        BOSS_ROAR, BOSS_TOSS, BOSS_SPLAT, BOSS_HIT, BOSS_HEAL, BOSS_ENRAGE, BOSS_SMACK, BOSS_DEFEAT,
        /** The new form bursts out at the end of an evolution: its roar over an explosion. */
        BOSS_EVOLVE_BURST,
        // litter handling
        PICKUP, THROW, THROW_WRONG
    }

    /**
     * Each boss has its own voice for the BOSS_* cues (see {@link #playBoss}): the Trash Monster
     * keeps the original garbage sounds, the others get their own.
     */
    public enum BossVoice {
        /** Level 1: squelchy garbage growls. */
        TRASH_MONSTER,
        /** Level 2: a wild animal made of litter - howls, snarls and yelps. */
        LITTER_BEAST,
        /** Level 3: a pompous king - brass fanfares, squelching produce, a sad trombone. */
        WASTE_KING,
        /** Level 4: a sewage morphling - gurgles, bubbles and splashing waves. */
        MORPHLING,
        /** Level 5: a scrap-metal golem of cars - engine revs, horns, clanks and crashes. */
        GOLEM
    }

    private static final float RATE = 44_100f;
    private static final String PREF_KEY = "sfxEnabled";
    // A few voices, so a long roar does not hold back the short hit sounds behind it.
    private static final ExecutorService PLAYER = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "SoundFx");
        t.setDaemon(true);
        return t;
    });
    private static final String PREF_MASTER = "masterVolume", PREF_MUSIC = "musicVolume", PREF_SFX = "sfxVolume";
    /** Default volume (percent) for the master, music and sound-effect sliders. */
    public static final int DEFAULT_VOLUME = 80;
    private static final SettingsStore STORE = SettingsStore.forPackageOf(SoundFx.class);
    private static volatile boolean enabled = loadEnabled();
    private static volatile int masterVolume = loadVolume(PREF_MASTER);
    private static volatile int musicVolume = loadVolume(PREF_MUSIC);
    private static volatile int sfxVolume = loadVolume(PREF_SFX);

    private SoundFx() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean on) {
        enabled = on;
        MusicPlayer.onEnabledChanged(); // background music shares this on/off setting
        STORE.putBoolean(PREF_KEY, on);   // skipped if the store is unavailable: the setting just won't persist
    }

    // ------------------------------------------------------------------ volume (0-100 %)

    public static int getMasterVolume() { return masterVolume; }
    public static int getMusicVolume() { return musicVolume; }
    public static int getSfxVolume() { return sfxVolume; }

    public static void setMasterVolume(int percent) { masterVolume = saveVolume(PREF_MASTER, percent); }
    public static void setMusicVolume(int percent) { musicVolume = saveVolume(PREF_MUSIC, percent); }
    public static void setSfxVolume(int percent) { sfxVolume = saveVolume(PREF_SFX, percent); }

    /** Sample multiplier for the background music: 0 when muted. */
    static double musicGain() { return enabled ? curve(masterVolume) * curve(musicVolume) : 0; }

    /** Sample multiplier for the sound effects: 0 when muted. */
    static double sfxGain() { return enabled ? curve(masterVolume) * curve(sfxVolume) : 0; }

    /** Loudness is heard roughly logarithmically, so the sliders use a squared curve. */
    private static double curve(int percent) {
        double k = percent / 100.0;
        return k * k;
    }

    private static int loadVolume(String key) {
        return clampVolume(STORE.getInt(key, DEFAULT_VOLUME));
    }

    private static int saveVolume(String key, int percent) {
        int v = clampVolume(percent);
        STORE.putInt(key, v);
        return v;
    }

    private static int clampVolume(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    private static boolean loadEnabled() {
        return STORE.getBoolean(PREF_KEY, true);
    }

    public static void play(Sound sound) {
        playRendered(() -> render(sound, 1));
    }

    /**
     * Plays a sound with its pitch scaled by {@code pitch} (1 = normal). Only the litter sounds
     * (PICKUP, THROW) use it, so a streak of pickups or correct sorts climbs a scale.
     */
    public static void play(Sound sound, double pitch) {
        playRendered(() -> render(sound, pitch));
    }

    /**
     * Plays a boss cue (one of the BOSS_* sounds) in that boss's own voice. Any other sound
     * plays as usual.
     */
    public static void playBoss(BossVoice voice, Sound cue) {
        playRendered(() -> renderBoss(voice, cue));
    }

    /**
     * The charge-up while a boss evolves: a throbbing riser in that boss's voice, lasting
     * {@code seconds} so it peaks right as the new form bursts out (play BOSS_EVOLVE_BURST then).
     */
    public static void playBossEvolve(BossVoice voice, double seconds) {
        playRendered(() -> evolveRiser(voice, seconds));
    }

    private static void playRendered(java.util.function.Supplier<double[]> renderer) {
        double gain = sfxGain();
        if (gain <= 0) return;
        PLAYER.execute(() -> {
            byte[] pcm = finish(renderer.get(), gain);
            AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format, 8192);
                line.start();
                line.write(pcm, 0, pcm.length);
                line.drain();
            } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
                // No usable audio output: stay silent.
            }
        });
    }

    private enum Wave { SQUARE, TRIANGLE, SAW, NOISE, SINE }

    private static double[] render(Sound sound) {
        return render(sound, 1);
    }

    private static double[] render(Sound sound, double pitch) {
        switch (sound) {
            case BLIP:
                return concat(tone(Wave.SQUARE, 523.25, 523.25, 0.04, 0.10, 0.01),
                        tone(Wave.SQUARE, 659.25, 659.25, 0.04, 0.05, 0.01));
            case TAB:
                return tone(Wave.TRIANGLE, 300, 600, 0.06, 0.20, 0.01);
            case COIN:
                return concat(tone(Wave.SQUARE, 987.77, 987.77, 0.08, 0.12, 0.08),
                        tone(Wave.SQUARE, 1318.51, 1318.51, 0.22, 0.08, 0.001));
            case FANFARE: {
                double[] notes = {440, 554.37, 659.25, 880};
                double[][] parts = new double[notes.length][];
                for (int i = 0; i < notes.length; i++) {
                    parts[i] = tone(Wave.SQUARE, notes[i], notes[i], i == notes.length - 1 ? 0.18 : 0.07,
                            0.10, 0.01);
                }
                return concat(parts);
            }
            case BOSS_ROAR: // road cracks open, then a low growling roar
                return concat(tone(Wave.NOISE, 0, 0, 0.12, 0.35, 0.05),
                        mix(tone(Wave.SAW, 120, 55, 0.95, 0.18, 0.02),
                                tone(Wave.SQUARE, 62, 40, 0.95, 0.07, 0.01),
                                tone(Wave.NOISE, 0, 0, 0.95, 0.10, 0.005)));
            case BOSS_TOSS: // garbage bag whooshing through the air
                return mix(tone(Wave.TRIANGLE, 260, 820, 0.22, 0.14, 0.02),
                        tone(Wave.NOISE, 0, 0, 0.22, 0.06, 0.01));
            case BOSS_SPLAT: // bag bursts on the road
                return mix(tone(Wave.SQUARE, 130, 40, 0.16, 0.15, 0.02),
                        tone(Wave.NOISE, 0, 0, 0.24, 0.17, 0.005));
            case BOSS_HIT: // the monster takes damage: crunchy grunt
                return concat(tone(Wave.SAW, 240, 120, 0.09, 0.24, 0.06),
                        tone(Wave.SQUARE, 150, 85, 0.10, 0.12, 0.01));
            case BOSS_HEAL: // it soaks up new trash: bubbly gurgle
                return concat(tone(Wave.TRIANGLE, 180, 360, 0.07, 0.16, 0.06),
                        tone(Wave.TRIANGLE, 220, 440, 0.07, 0.16, 0.06),
                        tone(Wave.TRIANGLE, 260, 560, 0.10, 0.16, 0.01));
            case BOSS_ENRAGE: // phase change: rising then falling double roar
                return concat(mix(tone(Wave.SAW, 85, 170, 0.40, 0.20, 0.10),
                                tone(Wave.NOISE, 0, 0, 0.40, 0.12, 0.05)),
                        mix(tone(Wave.SAW, 170, 70, 0.50, 0.20, 0.01),
                                tone(Wave.NOISE, 0, 0, 0.50, 0.12, 0.005)));
            case BOSS_SMACK: // the monster or a bag hits the player
                return mix(tone(Wave.SQUARE, 320, 140, 0.14, 0.16, 0.02),
                        tone(Wave.NOISE, 0, 0, 0.08, 0.14, 0.01));
            case BOSS_DEFEAT: // long collapsing groan, then a bright victory sparkle
                return concat(mix(tone(Wave.SAW, 200, 38, 1.20, 0.20, 0.01),
                        tone(Wave.NOISE, 0, 0, 1.20, 0.12, 0.004)), victorySparkle());
            case PICKUP: { // a soft click, a round "bloop" up into the bag, then a little bell
                double[] click = tone(Wave.NOISE, 0, 0, 0.012, 0.10, 0.01);
                double[] bloop = mix(tone(Wave.SINE, 380 * pitch, 900 * pitch, 0.075, 0.26, 0.08),
                        tone(Wave.TRIANGLE, 190 * pitch, 450 * pitch, 0.075, 0.06, 0.02));
                return mix(click, at(0.006, bloop), at(0.06, bell(1318.51 * pitch, 0.30, 0.11)));
            }
            case THROW: { // a whoosh, a deep thunk in the bin, then a bright two-note chime
                double[] whoosh = mix(tone(Wave.NOISE, 0, 0, 0.11, 0.015, 0.09),
                        tone(Wave.SINE, 260, 620, 0.11, 0.03, 0.08));
                return mix(whoosh, at(0.10, thump(170, 0.30)),
                        at(0.12, bell(1046.50 * pitch, 0.35, 0.12)),
                        at(0.20, bell(1567.98 * pitch, 0.55, 0.12)));
            }
            case THROW_WRONG: { // a whoosh, a dull thud off the wrong bin, a soft "bwomp-bwomp"
                double[] whoosh = mix(tone(Wave.NOISE, 0, 0, 0.11, 0.015, 0.09),
                        tone(Wave.SINE, 260, 620, 0.11, 0.03, 0.08));
                double[] bwomp = concat(tone(Wave.TRIANGLE, 233, 220, 0.13, 0.22, 0.08), silence(0.03),
                        tone(Wave.TRIANGLE, 175, 147, 0.28, 0.22, 0.005));
                return mix(whoosh, at(0.10, thump(120, 0.24)), at(0.15, bwomp));
            }
            case ERROR:
            default:
                return concat(tone(Wave.SAW, 150, 150, 0.08, 0.15, 0.06),
                        tone(Wave.SAW, 110, 110, 0.12, 0.06, 0.01));
        }
    }

    // ------------------------------------------------------------------ boss voices

    private static double[] renderBoss(BossVoice voice, Sound cue) {
        if (cue == Sound.BOSS_EVOLVE_BURST) return evolveBurst(voice);
        double[] voiced = bossVoiceSound(voice, cue);
        switch (cue) {   // a punchy low thump under every impact, so the hits land with weight
            case BOSS_HIT: return mix(voiced, thump(150, 0.26), tone(Wave.NOISE, 0, 0, 0.02, 0.14, 0.02));
            case BOSS_SPLAT: return mix(voiced, thump(110, 0.24));
            case BOSS_SMACK: return mix(voiced, thump(95, 0.28));
            // a deep sub-bass rumble under every roar and phase change, felt as much as heard
            case BOSS_ROAR: return mix(voiced, rumble(1.2, 0.26));
            case BOSS_ENRAGE: return mix(voiced, rumble(0.9, 0.24));
            default: return voiced;
        }
    }

    /** The evolution burst: the boss's own roar over a blast, a crash and a long rumble. */
    private static double[] evolveBurst(BossVoice voice) {
        double[] blast = mix(thump(85, 0.36), tone(Wave.NOISE, 0, 0, 0.55, 0.30, 0.002),
                tone(Wave.SAW, 160, 40, 0.35, 0.12, 0.004), rumble(1.4, 0.26));
        return mix(blast, at(0.05, bossVoiceSound(voice, Sound.BOSS_ROAR)));
    }

    /**
     * The evolution charge-up: a low throb that climbs in pitch while its pulse speeds up, a
     * rising hiss and a thin shimmer near the end, plus a layer in the boss's own voice.
     */
    private static double[] evolveRiser(BossVoice voice, double seconds) {
        double[] throb = tremolo(mix(tone(Wave.SAW, 45, 150, seconds, 0.05, 0.20),
                tone(Wave.SINE, 45, 150, seconds, 0.08, 0.22)), 3, 20, 0.6);
        double[] hiss = tone(Wave.NOISE, 0, 0, seconds, 0.01, 0.14);
        double[] shimmer = at(seconds * 0.45, tone(Wave.SINE, 500, 1800, seconds * 0.55, 0.005, 0.06));
        double[] flavour;
        switch (voice) {
            case LITTER_BEAST:   // a growl that winds up into a snarl
                flavour = risingWarble(Wave.SAW, 80, 220, 1.35, seconds, 26, 0.04, 0.16);
                break;
            case WASTE_KING: {   // a minor horn chord sliding up an octave
                double[] chord = new double[0];
                for (double hz : new double[] {130.81, 155.56, 196.00}) {
                    chord = mix(chord, tone(Wave.SAW, hz, hz * 2, seconds, 0.03, 0.10));
                }
                flavour = chord;
                break;
            }
            case MORPHLING: {    // bubbles boiling faster and higher
                java.util.List<double[]> parts = new java.util.ArrayList<>();
                double tAt = 0;
                while (tAt < seconds - 0.05) {
                    double k = tAt / seconds;
                    double hz = 220 + 900 * k + ThreadLocalRandom.current().nextDouble() * 120;
                    parts.add(tone(Wave.TRIANGLE, hz, hz * 1.8, 0.05, 0.06 + 0.12 * k, 0.02));
                    double gap = 0.12 - 0.09 * k;
                    parts.add(silence(gap));
                    tAt += 0.05 + gap;
                }
                flavour = mix(concat(parts.toArray(new double[0][])), tone(Wave.NOISE, 0, 0, seconds, 0.03, 0.12));
                break;
            }
            case GOLEM: {        // an engine revving to the redline, with a ratchet speeding up
                java.util.List<double[]> clicks = new java.util.ArrayList<>();
                double tAt = 0;
                while (tAt < seconds - 0.03) {
                    double k = tAt / seconds;
                    clicks.add(tone(Wave.NOISE, 0, 0, 0.02, 0.10 + 0.10 * k, 0.02));
                    double gap = 0.14 - 0.11 * k;
                    clicks.add(silence(gap));
                    tAt += 0.02 + gap;
                }
                flavour = mix(tone(Wave.SAW, 40, 260, seconds, 0.05, 0.16),
                        risingWarble(Wave.SQUARE, 35, 120, 1.25, seconds, 40, 0.03, 0.08),
                        concat(clicks.toArray(new double[0][])));
                break;
            }
            case TRASH_MONSTER:
            default:             // a squelchy, bubbling garbage gurgle rising up
                flavour = mix(risingWarble(Wave.SQUARE, 70, 190, 1.4, seconds, 30, 0.03, 0.12),
                        tone(Wave.NOISE, 0, 0, seconds, 0.02, 0.10));
                break;
        }
        return mix(throb, hiss, shimmer, flavour);
    }

    /**
     * Like {@link #warble} but the whole wobble climbs: slice {@code i} alternates between a low
     * pitch sliding from {@code fromHz} to {@code toHz} and that pitch times {@code ratio}.
     */
    private static double[] risingWarble(Wave wave, double fromHz, double toHz, double ratio, double seconds,
            int steps, double startGain, double endGain) {
        double[][] parts = new double[steps][];
        for (int i = 0; i < steps; i++) {
            double k0 = i / (double) steps, k1 = (i + 1) / (double) steps;
            double low0 = fromHz + (toHz - fromHz) * k0, low1 = fromHz + (toHz - fromHz) * k1;
            double from = i % 2 == 0 ? low0 : low0 * ratio, to = i % 2 == 0 ? low1 * ratio : low1;
            parts[i] = tone(wave, from, to, seconds / steps,
                    startGain * Math.pow(endGain / startGain, k0), startGain * Math.pow(endGain / startGain, k1));
        }
        return concat(parts);
    }

    /** Pulses a sound's volume, the pulse speeding up from {@code fromHz} to {@code toHz}. */
    private static double[] tremolo(double[] x, double fromHz, double toHz, double depth) {
        double[] out = new double[x.length];
        double phase = 0;
        for (int i = 0; i < x.length; i++) {
            double k = x.length <= 1 ? 0 : i / (double) (x.length - 1);
            phase += (fromHz + (toHz - fromHz) * k) / RATE;
            out[i] = x[i] * (1 - depth * 0.5 * (1 + Math.sin(2 * Math.PI * phase)));
        }
        return out;
    }

    /** A low, swelling rumble: a sub-bass sine sliding down plus dark noise, fading in and out. */
    private static double[] rumble(double seconds, double gain) {
        double[] swellIn = mix(tone(Wave.SINE, 58, 44, seconds * 0.3, gain * 0.2, gain),
                tone(Wave.NOISE, 0, 0, seconds * 0.3, gain * 0.05, gain * 0.25));
        double[] fade = mix(tone(Wave.SINE, 44, 32, seconds * 0.7, gain, gain * 0.02),
                tone(Wave.NOISE, 0, 0, seconds * 0.7, gain * 0.25, gain * 0.005));
        return concat(swellIn, fade);
    }

    private static double[] bossVoiceSound(BossVoice voice, Sound cue) {
        switch (voice) {
            case LITTER_BEAST: return litterBeast(cue);
            case WASTE_KING: return wasteKing(cue);
            case MORPHLING: return morphling(cue);
            case GOLEM: return golem(cue);
            case TRASH_MONSTER:
            default: return render(cue);
        }
    }

    /** Level 2 Litter Beast: a wild animal - howls, snarls, claw swipes and yelps. */
    private static double[] litterBeast(Sound cue) {
        switch (cue) {
            case BOSS_ROAR: // rustling leaves, then a rising and falling howl
                return concat(tone(Wave.NOISE, 0, 0, 0.10, 0.25, 0.05),
                        mix(tone(Wave.SAW, 170, 390, 0.35, 0.10, 0.18),
                                tone(Wave.NOISE, 0, 0, 0.35, 0.05, 0.08)),
                        mix(tone(Wave.SAW, 390, 140, 0.65, 0.18, 0.01),
                                tone(Wave.TRIANGLE, 195, 70, 0.65, 0.14, 0.01)));
            case BOSS_TOSS: // claw swipe flinging litter
                return mix(tone(Wave.NOISE, 0, 0, 0.12, 0.16, 0.01),
                        tone(Wave.SQUARE, 640, 210, 0.12, 0.10, 0.01));
            case BOSS_SPLAT: // crumpled litter lands with a rustle
                return mix(tone(Wave.NOISE, 0, 0, 0.20, 0.18, 0.004),
                        tone(Wave.TRIANGLE, 210, 80, 0.12, 0.18, 0.02));
            case BOSS_HIT: // a sharp yelp
                return concat(tone(Wave.SQUARE, 760, 380, 0.08, 0.16, 0.06),
                        tone(Wave.SAW, 380, 210, 0.10, 0.16, 0.01));
            case BOSS_HEAL: // three sniffs as it snuffles up new litter
                return concat(sniff(), silence(0.04), sniff(), silence(0.04),
                        mix(sniff(), tone(Wave.TRIANGLE, 260, 520, 0.06, 0.10, 0.02)));
            case BOSS_ENRAGE: // a long rattling snarl
                return mix(warble(Wave.SAW, 85, 135, 0.70, 14, 0.20, 0.03),
                        tone(Wave.NOISE, 0, 0, 0.70, 0.10, 0.01));
            case BOSS_SMACK: // a claw swipe connects
                return mix(tone(Wave.NOISE, 0, 0, 0.10, 0.18, 0.01),
                        tone(Wave.SQUARE, 420, 120, 0.13, 0.16, 0.02));
            case BOSS_DEFEAT: // falling whimpers, then the victory sparkle
                return concat(tone(Wave.SQUARE, 620, 320, 0.22, 0.14, 0.05), silence(0.05),
                        tone(Wave.SQUARE, 520, 240, 0.28, 0.12, 0.03), silence(0.05),
                        tone(Wave.TRIANGLE, 420, 120, 0.55, 0.16, 0.004), victorySparkle());
            default: return render(cue);
        }
    }

    /** Level 3 Waste King: royal brass, flung rotten produce, an offended "hmph" and a sad trombone. */
    private static double[] wasteKing(Sound cue) {
        switch (cue) {
            case BOSS_ROAR: // thunder, then a grand royal horn call
                return concat(tone(Wave.NOISE, 0, 0, 0.14, 0.30, 0.04),
                        horn(196.00, 0.12), horn(261.63, 0.12), horn(329.63, 0.12), horn(392.00, 0.55));
            case BOSS_TOSS: // a rotten tomato flung through the air
                return mix(tone(Wave.TRIANGLE, 380, 920, 0.16, 0.14, 0.03),
                        tone(Wave.NOISE, 0, 0, 0.10, 0.04, 0.01));
            case BOSS_SPLAT: // produce squelches on the ground
                return mix(tone(Wave.SQUARE, 230, 60, 0.12, 0.15, 0.02),
                        tone(Wave.NOISE, 0, 0, 0.16, 0.14, 0.004),
                        tone(Wave.TRIANGLE, 95, 40, 0.20, 0.18, 0.01));
            case BOSS_HIT: // an offended "hmph"
                return concat(tone(Wave.SAW, 330, 300, 0.07, 0.20, 0.08),
                        tone(Wave.SAW, 247, 215, 0.10, 0.18, 0.01));
            case BOSS_HEAL: // tribute coins pour into the treasury
                return concat(tone(Wave.SQUARE, 1318.51, 1318.51, 0.05, 0.16, 0.05),
                        tone(Wave.SQUARE, 1567.98, 1567.98, 0.05, 0.16, 0.05),
                        tone(Wave.SQUARE, 1975.53, 1975.53, 0.10, 0.14, 0.005));
            case BOSS_ENRAGE: // a dark, diminished horn blast
                return concat(horn(196.00, 0.14), horn(233.08, 0.14), mix(horn(277.18, 0.60),
                        tone(Wave.NOISE, 0, 0, 0.60, 0.08, 0.005)));
            case BOSS_SMACK: // a bonk from the royal sceptre
                return mix(tone(Wave.TRIANGLE, 920, 300, 0.08, 0.22, 0.02),
                        tone(Wave.NOISE, 0, 0, 0.05, 0.14, 0.01));
            case BOSS_DEFEAT: // a sad trombone, then the victory sparkle
                return concat(horn(233.08, 0.24), horn(220.00, 0.24), horn(207.65, 0.24),
                        mix(tone(Wave.SAW, 196, 160, 0.70, 0.16, 0.004),
                                tone(Wave.SQUARE, 98, 80, 0.70, 0.06, 0.002)),
                        victorySparkle());
            default: return render(cue);
        }
    }

    /** Level 4 Coastal Morphling: sewage gurgles, bubbles and crashing waves. */
    private static double[] morphling(Sound cue) {
        switch (cue) {
            case BOSS_ROAR: // a wave swells up, then a deep bubbling gurgle
                return concat(tone(Wave.NOISE, 0, 0, 0.30, 0.03, 0.28),
                        mix(warble(Wave.TRIANGLE, 70, 140, 0.80, 16, 0.25, 0.02),
                                tone(Wave.NOISE, 0, 0, 0.80, 0.18, 0.005)));
            case BOSS_TOSS: // a blob of sludge launched into the air
                return mix(tone(Wave.TRIANGLE, 200, 1000, 0.18, 0.16, 0.03),
                        tone(Wave.NOISE, 0, 0, 0.14, 0.06, 0.01));
            case BOSS_SPLAT: // a heavy splash
                return mix(tone(Wave.NOISE, 0, 0, 0.30, 0.22, 0.004),
                        tone(Wave.TRIANGLE, 620, 100, 0.18, 0.16, 0.01));
            case BOSS_HIT: // a wet "blub-blub"
                return concat(tone(Wave.TRIANGLE, 420, 150, 0.07, 0.24, 0.05),
                        tone(Wave.TRIANGLE, 320, 110, 0.09, 0.22, 0.01));
            case BOSS_HEAL: // bubbles rising as it soaks up trash
                return concat(bubble(480), bubble(700), bubble(590), bubble(880));
            case BOSS_ENRAGE: // the tide surges in with a deep moan
                return mix(tone(Wave.NOISE, 0, 0, 0.90, 0.06, 0.004),
                        concat(tone(Wave.NOISE, 0, 0, 0.35, 0.04, 0.24), tone(Wave.NOISE, 0, 0, 0.55, 0.24, 0.005)),
                        concat(tone(Wave.SAW, 60, 125, 0.40, 0.08, 0.18), tone(Wave.SAW, 125, 50, 0.50, 0.18, 0.01)));
            case BOSS_SMACK: // a wave crashes over the player
                return mix(tone(Wave.NOISE, 0, 0, 0.26, 0.24, 0.006),
                        tone(Wave.SQUARE, 210, 60, 0.14, 0.14, 0.02));
            case BOSS_DEFEAT: // it drains away down the sewer, then the victory sparkle
                return concat(mix(warble(Wave.TRIANGLE, 260, 340, 0.50, 10, 0.20, 0.08),
                                tone(Wave.NOISE, 0, 0, 0.50, 0.10, 0.04)),
                        warble(Wave.TRIANGLE, 90, 160, 0.70, 14, 0.18, 0.004), victorySparkle());
            default: return render(cue);
        }
    }

    /** Level 5 Gridlock Golem: revving engines, horns, screeching tyres and crunching metal. */
    private static double[] golem(Sound cue) {
        switch (cue) {
            case BOSS_ROAR: // an engine revs up, then a blaring two-tone horn
                return concat(mix(tone(Wave.SAW, 48, 150, 0.55, 0.14, 0.20),
                                warble(Wave.SQUARE, 40, 55, 0.55, 22, 0.08, 0.10)),
                        honk(0.55));
            case BOSS_TOSS: // a hubcap or car part screeches through the air
                return mix(tone(Wave.SQUARE, 1400, 900, 0.20, 0.10, 0.03),
                        tone(Wave.NOISE, 0, 0, 0.20, 0.10, 0.02));
            case BOSS_SPLAT: // a metal crash
                return mix(tone(Wave.NOISE, 0, 0, 0.30, 0.25, 0.004),
                        tone(Wave.SQUARE, 110, 40, 0.18, 0.16, 0.01),
                        tone(Wave.SAW, 320, 80, 0.10, 0.12, 0.01));
            case BOSS_HIT: // a ringing metal clang
                return mix(tone(Wave.SQUARE, 1108.73, 1108.73, 0.04, 0.14, 0.04),
                        tone(Wave.SQUARE, 739.99, 739.99, 0.16, 0.12, 0.004),
                        tone(Wave.TRIANGLE, 1479.98, 1479.98, 0.20, 0.10, 0.003));
            case BOSS_HEAL: // a ratchet wrench bolting scrap back on
                return concat(ratchet(), ratchet(), ratchet(), ratchet(),
                        tone(Wave.SQUARE, 220, 330, 0.06, 0.10, 0.02));
            case BOSS_ENRAGE: // two angry horn blasts over a screaming engine
                return mix(tone(Wave.SAW, 60, 210, 0.85, 0.12, 0.06),
                        concat(honk(0.25), silence(0.08), honk(0.50)));
            case BOSS_SMACK: // a short honk and a bump
                return mix(honk(0.12), concat(silence(0.04),
                        mix(tone(Wave.NOISE, 0, 0, 0.10, 0.20, 0.01), tone(Wave.SQUARE, 160, 60, 0.10, 0.16, 0.02))));
            case BOSS_DEFEAT: // the engine sputters and dies, then the victory sparkle
                return concat(sputter(140), silence(0.06), sputter(110), silence(0.10), sputter(80), silence(0.16),
                        mix(tone(Wave.SAW, 70, 30, 0.60, 0.16, 0.004), tone(Wave.NOISE, 0, 0, 0.60, 0.08, 0.004)),
                        victorySparkle());
            default: return render(cue);
        }
    }

    /** Bright rising bell arpeggio played after every boss defeat, the last note left to ring. */
    private static double[] victorySparkle() {
        double[] notes = {659.25, 783.99, 1046.50, 1318.51};
        double[][] parts = new double[notes.length][];
        for (int i = 0; i < notes.length; i++) {
            parts[i] = at(0.09 * i, bell(notes[i], i == notes.length - 1 ? 0.9 : 0.45, 0.12));
        }
        return mix(parts);
    }

    /**
     * A bell-like ding: a sine with a few quieter overtones that die away faster, so it starts
     * bright and rings out pure.
     */
    private static double[] bell(double hz, double seconds, double gain) {
        return mix(tone(Wave.SINE, hz, hz, seconds, gain, 0.0005),
                tone(Wave.SINE, hz * 2, hz * 2, seconds * 0.5, gain * 0.35, 0.0005),
                tone(Wave.SINE, hz * 3.01, hz * 3.01, seconds * 0.25, gain * 0.15, 0.0005),
                tone(Wave.TRIANGLE, hz, hz, 0.02, gain * 0.25, 0.005));
    }

    /** A deep, round impact: a sine that drops in pitch fast, with a short soft crunch on top. */
    private static double[] thump(double hz, double gain) {
        return mix(tone(Wave.SINE, hz, hz * 0.32, 0.16, gain, 0.003),
                tone(Wave.NOISE, 0, 0, 0.035, gain * 0.45, 0.005));
    }

    /** {@code sound} delayed by {@code seconds}, for layering with {@link #mix}. */
    private static double[] at(double seconds, double[] sound) {
        return concat(silence(seconds), sound);
    }

    /** A brassy note: a saw lead with a soft square an octave below. */
    private static double[] horn(double hz, double seconds) {
        return mix(tone(Wave.SAW, hz, hz, seconds, 0.16, 0.10), tone(Wave.SQUARE, hz / 2, hz / 2, seconds, 0.06, 0.03));
    }

    /** A two-tone car horn. */
    private static double[] honk(double seconds) {
        return mix(tone(Wave.SQUARE, 349.23, 349.23, seconds, 0.12, 0.08),
                tone(Wave.SQUARE, 440.00, 440.00, seconds, 0.12, 0.08));
    }

    private static double[] sniff() {
        return mix(tone(Wave.NOISE, 0, 0, 0.06, 0.04, 0.16), tone(Wave.TRIANGLE, 300, 420, 0.06, 0.06, 0.10));
    }

    private static double[] bubble(double hz) {
        return concat(tone(Wave.TRIANGLE, hz, hz * 1.8, 0.05, 0.20, 0.03), silence(0.03));
    }

    private static double[] ratchet() {
        return concat(mix(tone(Wave.NOISE, 0, 0, 0.025, 0.20, 0.02), tone(Wave.SQUARE, 900, 700, 0.025, 0.10, 0.02)),
                silence(0.035));
    }

    /** A few chugs of a failing engine around {@code hz}. */
    private static double[] sputter(double hz) {
        return concat(mix(tone(Wave.SAW, hz, hz * 0.8, 0.07, 0.18, 0.04), tone(Wave.NOISE, 0, 0, 0.07, 0.10, 0.02)),
                silence(0.03),
                mix(tone(Wave.SAW, hz * 0.9, hz * 0.7, 0.07, 0.16, 0.03), tone(Wave.NOISE, 0, 0, 0.07, 0.08, 0.02)));
    }

    /**
     * A wobbling tone: {@code steps} equal slices alternating between two pitches, with one volume
     * decay over the whole length (growls, gurgles, engine rumble).
     */
    private static double[] warble(Wave wave, double lowHz, double highHz, double seconds, int steps,
            double startGain, double endGain) {
        double[][] parts = new double[steps][];
        for (int i = 0; i < steps; i++) {
            double k0 = i / (double) steps, k1 = (i + 1) / (double) steps;
            double from = i % 2 == 0 ? lowHz : highHz, to = i % 2 == 0 ? highHz : lowHz;
            parts[i] = tone(wave, from, to, seconds / steps,
                    startGain * Math.pow(endGain / startGain, k0), startGain * Math.pow(endGain / startGain, k1));
        }
        return concat(parts);
    }

    private static double[] silence(double seconds) {
        return new double[(int) (seconds * RATE)];
    }

    /** Fade-in and fade-out length of every tone, so no tone starts or stops with a click. */
    private static final double EDGE_SECONDS = 0.003;

    /** One tone with a linear pitch slide and an exponential volume decay. */
    private static double[] tone(Wave wave, double fromHz, double toHz, double seconds,
            double startGain, double endGain) {
        int n = (int) (seconds * RATE);
        double[] out = new double[n];
        int edge = Math.max(1, Math.min(n / 4, (int) (EDGE_SECONDS * RATE)));
        double phase = 0, noise = 0;
        // one-pole low-pass that turns harsh white noise into a softer, rounder hiss
        double noiseAlpha = 1 - Math.exp(-2 * Math.PI * 5_000 / RATE);
        for (int i = 0; i < n; i++) {
            double k = n <= 1 ? 0 : i / (double) (n - 1);
            double hz = fromHz + (toHz - fromHz) * k;
            double dt = hz / RATE;
            phase = (phase + dt) % 1.0;
            double sample;
            switch (wave) {
                case SQUARE:
                    sample = (phase < 0.5 ? 1 : -1) + blep(phase, dt) - blep((phase + 0.5) % 1.0, dt);
                    sample *= 0.8;   // a square is louder than the other waves at the same peak
                    break;
                case TRIANGLE: sample = 4 * Math.abs(phase - 0.5) - 1; break;
                case SINE: sample = Math.sin(2 * Math.PI * phase); break;
                case NOISE:
                    noise += noiseAlpha * (ThreadLocalRandom.current().nextDouble() * 2 - 1 - noise);
                    sample = noise * 1.8;
                    break;
                default: sample = 2 * phase - 1 - blep(phase, dt); break;
            }
            double gain = startGain * Math.pow(endGain / startGain, k);
            double fade = Math.min(1, Math.min((i + 1) / (double) edge, (n - i) / (double) edge));
            out[i] = sample * gain * 2.5 * fade;
        }
        return out;
    }

    /** PolyBLEP correction: smooths a wave's jump so it does not alias into a harsh fizz. */
    private static double blep(double t, double dt) {
        if (dt <= 0) return 0;
        if (t < dt) {
            t /= dt;
            return t + t - t * t - 1;
        }
        if (t > 1 - dt) {
            t = (t - 1) / dt;
            return t * t + t + t + 1;
        }
        return 0;
    }

    /** Layers sounds on top of each other (they all start together). */
    private static double[] mix(double[]... layers) {
        int len = 0;
        for (double[] l : layers) len = Math.max(len, l.length);
        double[] out = new double[len];
        for (double[] l : layers) for (int i = 0; i < l.length; i++) out[i] += l[i];
        return out;
    }

    private static final double REVERB_TAIL = 0.30, REVERB_WET = 0.16;

    /**
     * Turns a rendered sound into 16-bit little-endian PCM: adds a short room echo (so sounds
     * ring instead of stopping dead), applies the volume, and soft-limits peaks instead of
     * clipping them.
     */
    private static byte[] finish(double[] dry, double gain) {
        double[] in = concat(dry, silence(REVERB_TAIL));
        double[] wet = new double[in.length];
        // Schroeder reverb: four damped comb filters in parallel, then two all-pass filters.
        double[] combMs = {29.7, 37.1, 41.1, 43.7};
        for (double ms : combMs) {
            double[] buf = new double[(int) (ms / 1000 * RATE)];
            int idx = 0;
            double low = 0;
            for (int i = 0; i < in.length; i++) {
                double y = buf[idx];
                low = y * 0.65 + low * 0.35;   // damping: the echo gets darker as it fades
                buf[idx] = in[i] + low * 0.72;
                idx = (idx + 1) % buf.length;
                wet[i] += y / combMs.length;
            }
        }
        for (double ms : new double[] {5.0, 1.7}) {
            double[] buf = new double[(int) (ms / 1000 * RATE)];
            int idx = 0;
            for (int i = 0; i < wet.length; i++) {
                double delayed = buf[idx];
                double x = wet[i];
                buf[idx] = x + delayed * 0.7;
                wet[i] = delayed - x * 0.7;
                idx = (idx + 1) % buf.length;
            }
        }
        byte[] pcm = new byte[in.length * 2];
        int fadeOut = (int) (0.08 * RATE);   // the echo tail fades away instead of stopping dead
        for (int i = 0; i < in.length; i++) {
            double tail = Math.min(1, (in.length - i) / (double) fadeOut);
            double x = (in[i] + wet[i] * REVERB_WET * tail) * 0.9;
            double y = Math.tanh(x) * gain;   // soft limit
            int v = (int) Math.round(Math.max(-1, Math.min(1, y)) * 32_000);
            pcm[2 * i] = (byte) v;
            pcm[2 * i + 1] = (byte) (v >> 8);
        }
        return pcm;
    }

    private static double[] concat(double[]... parts) {
        int len = 0;
        for (double[] p : parts) len += p.length;
        double[] out = new double[len];
        int at = 0;
        for (double[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }
}
