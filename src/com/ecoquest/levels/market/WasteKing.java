package com.ecoquest.levels.market;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import com.ecoquest.world.Entity;
import com.ecoquest.world.Garbage;
import com.ecoquest.world.GarbageType;
import com.ecoquest.world.Level;
import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.Player;
import com.ecoquest.world.TrashBin;
import com.ecoquest.world.boss.BossCore;
import com.ecoquest.world.boss.BossEvolution;
import com.ecoquest.world.boss.BossParticles;
import com.ecoquest.world.boss.TrashBoss;
import com.ecoquest.world.props.Car;
import com.ecoquest.world.props.LampPost;
import com.ecoquest.world.props.Puddle;
import com.ecoquest.world.props.RottenPile;
import com.ecoquest.world.props.StaticBlock;
import com.ecoquest.world.props.Tree;
import static com.ecoquest.world.Config.*;
import static com.ecoquest.levels.market.Level3Market.SPRITE;

/**
 * The Waste King, following the Level 1 rules ({@link TrashBoss}): its life is the trash left in
 * the market. It bursts up out of its heap in the plaza and lands with a springy squash, then
 * breathes, blinks, follows you with its eyes, waves now and then, and its cape and crown sway.
 * Touching its heap hurts. Its abilities, all telegraphed:
 * <ul>
 *   <li><b>Rotten produce barrage</b>: flings 2 / 3 / 4 (by phase) rotten tomatoes, fish, mangoes
 *       and cabbages off its fork at marked spots. A hit does no damage and leaves no litter; it
 *       only slows you. Each one leaves a {@link RottenPile} that slows anyone walking through it
 *       for {@value RottenPile#LIFETIME} s.</li>
 *   <li><b>Fork shockwave</b> (on every wrong sort, and every {@value #SHOCK_EVERY} s from phase 2):
 *       slams its fork and a shockwave ring spreads {@value #SHOCK_RADIUS} px. It does no damage
 *       but stuns you if it catches you.</li>
 *   <li><b>Royal decree: can soldiers</b> (phase 2+): raises its fork and summons crushed-can
 *       soldiers that march at you (1 HP on contact) and fall apart after a while.</li>
 *   <li><b>Royal warp + crown boomerang</b> (phase 3): sinks into its heap, rises again right
 *       next to you and hurls its crown, which curves out past you and back (1 HP on a hit); the
 *       king stays bald and furious until it returns, then warps back to its throne.</li>
 *   <li><b>Poison smoke</b> (after each warp next to you): a cloud of toxic fumes billows up
 *       around the spot where it rose ({@value #SMOKE_RADIUS} px). It swells for
 *       {@value #SMOKE_GROW} s, then slows you (no damage) while you stand in it, until it clears.</li>
 * </ul>
 * Every point of damage makes it flinch, flash and lose a chunk of rubbish as it springs down a
 * size (its size follows its HP). At 0 HP its crown flies off, it deflates into the heap,
 * seedlings sprout and it fades away.
 */
final class WasteKing extends Entity implements TrashBoss {
    /** The market it rules: its heap, its litter and its bins. */
    private final Level3Market market;
    /** Waste King timings (seconds): rising out of the heap, a slam / throw, a hit flinch, the defeat, the fade. */
    static final double KING_RISE = 1.5, KING_ANGRY = 1.1, KING_HURT = 0.55, KING_DEFEAT = 2.6, KING_FADE = 0.8;
    /** Seconds between the Waste King's rotten-produce barrages, per phase (index = phase - 1). */
    static final double[] KING_THROW_EVERY = {10, 7.5, 5.5};

    static final double SHOCK_EVERY = 12, SHOCK_RADIUS = 92;
    private static final double SHOCK_TIME = 0.65, SHOCK_STUN = 1.0, PRODUCE_SLOW = 2.5;
    /** Hit radius (px) of a trash meteor; the old thrown produce used 13. */
    private static final double METEOR_RADIUS = 22;
    /** Trash meteors per volley, in every phase. */
    private static final int METEOR_COUNT = 4;
    private static final double SUMMON_TIME = 0.9, SUMMON_AT = 0.55, SUMMON_EVERY = 14;
    /** Crown boomerang: wind-up (its path is shown as a dashed line), out-and-back flight time, cooldown. */
    private static final double CROWN_WIND = 0.9, CROWN_FLIGHT = 2.8, CROWN_EVERY = 9;
    /** The thrown crown is drawn this much bigger than the one on its head. */
    private static final double CROWN_SCALE = 1.45, CROWN_HIT = 13;
    /** Royal warp: seconds to sink into the heap, and to rise again somewhere else. */
    private static final double WARP_SINK = 0.45, WARP_RISE = 0.55;
    /** Poison smoke after a warp: radius (px), swell time (harmless), seconds between slow refreshes. */
    static final double SMOKE_RADIUS = 60, SMOKE_GROW = 0.7, SMOKE_TICK = 0.5;
    private static final double SMOKE_TIME = 5.0, SMOKE_SLOW = 1.2;
    /** Rotten produce in flight: landing x, y, seconds until it lands, kind (each leaves a slowing pile). */
    private final List<double[]> pendingPiles = new ArrayList<>();
    private final int[] smokeCols = {0x8FBF4A, 0x6FA03A, 0xA88AC8, 0x7E9A50};
    private final int[] produceKinds = {BossCore.TOMATO, BossCore.FISH, BossCore.MANGO, BossCore.CABBAGE};

    /** Its own clock (shadows the market's), so it can rise during the intro while the market is frozen. */
    private double time;
    private final double bornAt = 0;
    private final PixelCanvas canvas = new PixelCanvas(WasteKingSprites.W, WasteKingSprites.H);
    // the frame picked for this draw, and the white flash, red rage tint and sideways shake laid over it
    private WasteKingSprites.Clip clip = WasteKingSprites.Clip.IDLE;
    private int clipVariant;
    private double clipU, flash, rage, shakeX;
    private final BossParticles fx = new BossParticles();
    private final BossCore core = new BossCore();
    private final PixelCanvas crownCanvas = new PixelCanvas(WasteKingSprites.CROWN_W, WasteKingSprites.CROWN_H);
    private final List<CanSoldier> soldiers = new ArrayList<>();
    /** Displayed size, sprung toward the size its HP calls for, so each change bounces a little. */
    private double size, sizeVel;
    private double angryAt = -99, hurtAt = -99, defeatAt = -1, waveAt = -99, nextWave = 6;
    private double throwTimer = 3, shockTimer = 5, soldierTimer = 3, crownTimer = 3;
    private double lookX, steamClock;
    private boolean landed, slammed, throwing;
    private Player target;
    // fork shockwave (-1 = none)
    private double shockAge = -1, shockR;
    // royal decree
    private double summonAt = -99;
    private boolean summoned;
    // where the heap stands (the throne in the plaza, or next to the player during a warp)
    private double kx, ky;
    private final StaticBlock body;
    private boolean bodyPending;
    // royal warp: started at (-99 = none), where to, and whether it is the trip back
    private double warpAt = -99, warpX, warpY;
    private boolean warpBack, warpMoved, crownAfterWarp;
    // poison smoke (-1 = none): age, where it hangs, seconds until it slows again, toast shown yet
    private double smokeAge = -1, smokeX, smokeY, smokeHurt;
    private boolean smokeWarned;
    // crown boomerang (-1 = on its head)
    private double crownThrowAt = -99, crownAge = -1, cbX, cbY, cbZ;
    private double cbSX, cbSY, cbTX, cbTY, cbCX, cbCY, cbC2X, cbC2Y;
    private boolean crownHit;
    // the crown knocked off on defeat
    private boolean crownFlying;
    private double crX, crY, crZ, crVX, crVZ, crRot, crSpin;

    private final int[] dust = {0xC9BFA6, 0xB0A68C, 0xDCD3BE};
    private final int[] rubbish = {0xE34B4B, 0x3B8FD9, 0xF2D33B, 0xF4F4F4, 0xC98C4A, 0x7CC46A, 0xA8743A, 0x8E44AD};
    /** Evolution form: 1 Waste King, 2 Rotten Tyrant (phase 2), 3 Emperor of Filth (phase 3). */
    private int form = 1;
    private final BossEvolution evo = new BossEvolution();
    /** Glow it heats to while evolving into each form (index = form). */
    private final int[] evolveGlow = {0, 0, 0x8CFF4A, 0xFF4A1E};
    private final int[] steam = {0xF2EEE8, 0xDCD6CE};

    WasteKing(Level3Market market, StaticBlock body) {
        super(market.art.pile.x - 26 * SPRITE, market.art.pile.y - 20 * SPRITE, (int) (52 * SPRITE), (int) (24 * SPRITE));
        this.market = market;
        kx = market.art.pile.x;
        ky = market.art.pile.y;
        this.body = body;
        size = targetSize();
        double gx = baseX(), gy = baseY();
        fx.burst(BossParticles.PUFF, gx, gy, 2, 12, 40, 6, 0.9, dust);
        fx.burst(BossParticles.BIT, gx, gy, 4, 14, 55, 80, 1.4, rubbish);
    }

    private double baseX() { return kx; }
    private double baseY() { return ky + 6 * SPRITE; }
    private boolean warping() { return time - warpAt < WARP_SINK + WARP_RISE; }
    /** 1 = standing, 0 = sunk into the ground (during a warp). */
    private double warpEmerge() {
        double t = time - warpAt;
        if (t < 0 || t >= WARP_SINK + WARP_RISE) return 1;
        return t < WARP_SINK ? 1 - PixelCanvas.easeIn(t / WARP_SINK) : (t - WARP_SINK) / WARP_RISE;
    }
    private double age() { return time - bornAt; }
    /** ~0.88 of the art size at full HP, down to ~0.59 near the end. */
    private double targetSize() { return 0.59 + 0.29 * core.hpShare(); }
    private double deathTime() { return defeatAt < 0 ? -1 : time - defeatAt; }
    private boolean crownOut() { return crownAge >= 0; }
    /** True while an ability animation is playing, so they never overlap. */
    private boolean busy() {
        return time - angryAt < KING_ANGRY || time - summonAt < SUMMON_TIME || time - crownThrowAt < CROWN_WIND + 0.3
                || warping() || crownOut() || crownAfterWarp;
    }
    private double headX() { return baseX() + Math.sin(time * 0.9) * 0.45 * size; }

    // ------------------------------------------------------------ TrashBoss
    @Override public Entity entity() { return this; }
    @Override public String bossName() {
        return form == 3 ? "EMPEROR OF FILTH" : form == 2 ? "ROTTEN TYRANT" : "WASTE KING";
    }
    @Override public String introMessage() {
        return "The WASTE KING rose from its heap and dumped more trash! Its life is the trash left - sort every piece to beat it!";
    }
    @Override public String phaseMessage(int phase) {
        return phase == 2 ? "PHASE 2: The Waste King summons can soldiers and slams the ground - keep your distance!"
                : "PHASE 3: ENRAGED! The Waste King warps next to you in poison smoke and hurls its crown - finish it!";
    }
    @Override public String defeatMessage() { return "The market is clean - the Waste King is defeated!"; }
    @Override public Intro intro() { return formIntro(form); }
    @Override public Intro formIntro(int f) {
        if (f == 3) return new Intro("THE THRONE IS ON FIRE", "THE KING IS ASCENDING",
                "Horns, iron and fire... a king no longer - an EMPEROR!", "THE EMPEROR OF FILTH",
                "KNEEL! HE WARPS IN POISON SMOKE AND HURLS HIS CROWN!", 0xFF4A1E);
        if (f == 2) return new Intro("THE CROWN IS RUSTING", "THE KING IS ROTTING",
                "Mould spreads over the royal bag and the cape is tearing...", "THE ROTTEN TYRANT",
                "HE SUMMONS CAN SOLDIERS AND SLAMS THE GROUND!", 0x8CFF4A);
        return new Intro("THE MARKET'S RULER HAS AWOKEN", "THE TRASH HEAP IS SHAKING",
                "All hail... the king of garbage?", "THE WASTE KING",
                "BOW BEFORE HIS ROTTEN ROYAL DECREE!", 0xF4CC4C);
    }

    // ------------------------------------------------------------ evolution
    @Override public boolean transformTo(int phase) {
        if (isDying() || isEmerging() || evo.active() || phase <= form || phase > 3) return false;
        evo.start(phase);
        angryAt = summonAt = crownThrowAt = -99;   // drops whatever it was doing
        throwing = false;
        if (warping()) warpAt = -99;
        if (crownOut()) crownAge = -1;             // the crown snaps back onto its head
        crownAfterWarp = false;
        fx.burst(BossParticles.BIT, baseX(), baseY(), 10 * size, 16, 45, 60, 1.3, rubbish);
        return true;
    }
    @Override public boolean isTransforming() { return evo.active(); }
    @Override public double transformTime() { return BossEvolution.TIME; }
    @Override public double transformBurstTime() { return BossEvolution.BURST; }

    private void updateEvolution(double dt) {
        int events = evo.update(dt);
        double gx = baseX(), gy = baseY();
        java.util.Random r = fx.rng();
        if (evo.breaking() && r.nextDouble() < dt * 18)
            fx.add(BossParticles.PUFF, gx + r.nextGaussian() * 12 * size, gy - 4, 20 * size, r.nextGaussian() * 16, 0,
                    8, 0.7, steam[r.nextInt(steam.length)], 2);
        if (evo.reforming() && r.nextDouble() < dt * 22)
            fx.add(BossParticles.SPARK, gx + r.nextGaussian() * 16 * size, gy - 4, 4 + r.nextDouble() * 14,
                    r.nextGaussian() * 4, 0, 30 + r.nextDouble() * 20, 0.9, evolveGlow[evo.target()], 1);
        if ((events & BossEvolution.SWAPPED) != 0) form = evo.target();
        if ((events & BossEvolution.BURST_NOW) != 0) {
            int hot = evolveGlow[form];
            fx.burst(BossParticles.SPARK, gx, gy - 20 * size, 20, 40, 60, 30, 0.9, new int[] {hot, 0xFFF6E0, 0xFFE070});
            fx.burst(BossParticles.BIT, gx, gy, 10 * size, 16, 55, 80, 1.4, rubbish);
            fx.burst(BossParticles.PUFF, gx, gy, 2, 12, 40, 6, 0.9, dust);
        }
        if ((events & BossEvolution.DONE) != 0) {
            throwTimer = Math.max(throwTimer, 2.5);  // a breather before it attacks again
            shockTimer = Math.max(shockTimer, 3);
            soldierTimer = Math.max(soldierTimer, 3);
            crownTimer = Math.max(crownTimer, 3);
        }
    }

    @Override public void syncHp(int trashLeft) {
        int before = core.hp();
        boolean risen = age() >= KING_RISE;
        if (core.syncHp(trashLeft, risen)) defeat();
        else if (core.hp() < before && risen) hurt();
    }
    @Override public int getHp() { return core.hp(); }
    @Override public int getPeakHp() { return core.peakHp(); }
    @Override public int getPhase() { return core.phase(); }
    @Override public boolean isEmerging() { return age() < KING_RISE; }
    @Override public boolean isDying() { return defeatAt >= 0; }
    @Override public boolean isGone() { return defeatAt >= 0 && deathTime() >= KING_DEFEAT + KING_FADE; }
    @Override public boolean isDangerous() { return !isEmerging() && defeatAt < 0 && !warping() && !evo.active(); }
    @Override public double getHitFlash() { return core.hitFlash(); }
    @Override public double getHealFlash() { return core.healFlash(); }
    @Override public List<Strike> consumeStrikes() { return core.consumeStrikes(); }
    @Override public boolean consumeToss() { return core.consumeToss(); }
    @Override public int consumeHpChange() { return core.consumeHpChange(); }
    @Override public int consumePhaseChange() { return core.consumePhaseChange(); }
    @Override public boolean consumeDefeated() { return core.consumeDefeated(); }

    /** Touching the heap hurts (the heap itself is solid, so this reaches just past its edge). */
    @Override public boolean isTouching(Player p) {
        if (!isDangerous()) return false;
        double dx = (p.centerX() - baseX()) / (26 * size + 6 - Player.HIT_SHRINK),
               dy = (p.getY() + Player.H - 2 - (baseY() - 6)) / (12 * size + 6 - Player.HIT_SHRINK);
        return dx * dx + dy * dy <= 1;
    }

    @Override public double[] knockBack(Player p) {
        double dx = p.centerX() - baseX(), dy = p.centerY() - (baseY() - 8);
        double len = Math.max(0.001, Math.hypot(dx, dy));
        return new double[] { dx / len * 16, dy / len * 16 };
    }

    /** Can soldiers and the flying crown hurt on contact. */
    @Override public Contact hazardContact(Player p) {
        double px = p.centerX(), py = p.getY() + Player.H - 3;
        for (CanSoldier s : soldiers)
            if (s.dangerous() && Math.hypot(s.fx - px, s.fy - py) < 8 - Player.HIT_SHRINK)
                return new Contact(s.fx, s.fy, "A can soldier poked you with its spear! -1 HP");
        if (crownOut() && !crownHit && Math.hypot(cbX - px, cbY - py) < CROWN_HIT - Player.HIT_SHRINK) {
            crownHit = true;
            return new Contact(cbX, cbY, "The Waste King's crown smacked you! -1 HP");
        }
        return null;
    }

    // ------------------------------------------------------------ reactions
    private void hurt() {
        hurtAt = time;
        double gx = baseX(), gy = baseY();
        java.util.Random r = fx.rng();
        for (int i = 0; i < 3; i++) {      // a chunk of rubbish pops off the heap
            double a = r.nextDouble() * Math.PI * 2;
            fx.add(BossParticles.BIT, gx + Math.cos(a) * 14 * size, gy - 4, 10 * size, Math.cos(a) * 45, Math.sin(a) * 20,
                    70 + r.nextDouble() * 40, 1.3, rubbish[r.nextInt(rubbish.length)], 2);
        }
        for (int i = 0; i < 6; i++)
            fx.add(BossParticles.SPARK, gx + r.nextGaussian() * 12 * size, gy - 30 * size, r.nextDouble() * 10,
                    r.nextGaussian() * 6, 0, 10, 0.5, 0xFFFFFF, 1);
    }

    /** A wrong sort: it rages and slams its fork, sending out a shockwave. */
    void enrage() {
        if (!isDangerous() || time - angryAt < KING_ANGRY || crownAfterWarp) return;
        angryAt = time;
        slammed = false;
        throwing = false;
    }

    private void defeat() {
        if (defeatAt >= 0) return;
        defeatAt = time;
        throwing = false;
        shockAge = -1;
        warpAt = -99;                           // falls wherever it stands
        crownAfterWarp = false;
        smokeAge = -1;
        pendingPiles.clear();
        for (CanSoldier s : soldiers) s.poof();
    }

    // ------------------------------------------------------------ update
    @Override public void update(double dt, Player player, Level level) {
        time += dt;
        target = player;
        fx.update(dt);
        core.update(dt, player);
        if (evo.active()) {                     // evolving: nothing else moves
            updateEvolution(dt);
            return;
        }
        updateSoldiers(dt, level);
        updateBody(player);
        double a = age();
        // springy size
        double k = 140, damp = 13;
        sizeVel += ((targetSize() - size) * k - sizeVel * damp) * dt;
        size += sizeVel * dt;
        // eyes follow the player
        double tlx = Math.max(-1, Math.min(1, (player.centerX() - baseX()) / 60.0));
        lookX += (tlx - lookX) * Math.min(1, dt * 6);

        if (!landed && a >= KING_RISE) {        // thud
            landed = true;
            fx.burst(BossParticles.PUFF, baseX(), baseY(), 1, 10, 36, 4, 0.7, dust);
            if (core.hpKnown() && core.hp() == 0) syncHp(0);   // the market was already clean
        }
        if (defeatAt >= 0) {
            updateDefeat(dt);
            return;
        }
        updateShockwave(dt);
        updateSmoke(dt);
        updatePiles(dt);
        updateWarp();
        updateCrown(dt);
        if (isEmerging()) return;

        int phase = core.phase();
        throwTimer -= dt;
        if (phase >= 2) { shockTimer -= dt; soldierTimer -= dt; }
        if (phase >= 3 && !crownOut()) crownTimer -= dt;
        if (!busy()) {                          // pick the next ability
            if (throwTimer <= 0) {
                throwTimer = KING_THROW_EVERY[phase - 1];
                angryAt = time;
                slammed = false;
                throwing = true;
            } else if (phase >= 3 && crownTimer <= 0 && !crownOut()) {
                crownTimer = CROWN_EVERY;
                double[] spot = warpSpotNear(target, level);
                if (spot != null) startWarp(spot[0], spot[1], false);   // rises next to you, then throws
                else startCrownThrow();
            } else if (phase >= 2 && soldierTimer <= 0) {
                soldierTimer = SUMMON_EVERY;
                summonAt = time;
                summoned = false;
            } else if (phase >= 2 && shockTimer <= 0) {
                shockTimer = SHOCK_EVERY;
                enrage();
            }
        }

        double gx = baseX(), gy = baseY();
        double ang = time - angryAt;
        if (ang >= 0 && ang < KING_ANGRY) {
            steamClock += dt;
            if (steamClock > 0.07 && ang < 0.9 && !throwing) {   // steam out of the crown
                steamClock = 0;
                java.util.Random r = fx.rng();
                fx.add(BossParticles.PUFF, gx + r.nextGaussian() * 6 * size, gy, 52 * size, r.nextGaussian() * 8, 0,
                        22 + r.nextDouble() * 10, 0.7, steam[r.nextInt(steam.length)], 2);
            }
            if (!slammed && ang >= KING_ANGRY * 0.45) {
                slammed = true;
                if (throwing) {                 // raises its fork: rotten produce meteors crash down
                    meteorProduce();
                    throwing = false;
                } else {                        // the fork hits the ground: shockwave
                    double tipX = gx + 34 * size;
                    fx.burst(BossParticles.PUFF, tipX, gy - 2, 1, 8, 30, 4, 0.6, dust);
                    fx.burst(BossParticles.BIT, tipX, gy - 2, 2, 7, 50, 70, 1.2, rubbish);
                    shockAge = 0;
                    shockR = 0;
                }
            }
        }
        if (!summoned && time - summonAt >= SUMMON_AT && time - summonAt < SUMMON_TIME) {
            summoned = true;
            summonSoldiers(phase == 3 ? 3 : 2, level);
        }
        if (a > nextWave && !busy()) {          // a royal wave now and then
            waveAt = time;
            nextWave = a + 7 + fx.rng().nextDouble() * 5;
        }
    }

    /**
     * Burning piles of trash crash down like meteors from above the screen onto marked spots
     * around the player: the first right where they are heading, the rest scattered nearby,
     * each a little later. Each leaves a slowing pile of rot.
     */
    private void meteorProduce() {
        int count = METEOR_COUNT;
        java.util.Random r = fx.rng();
        // a burst of rotten bits shoots up off the fork into the sky
        double forkX = baseX() + 20 * size;
        for (int i = 0; i < 10; i++) {
            fx.add(BossParticles.BIT, forkX + r.nextGaussian() * 3, baseY(), 58 * size, r.nextGaussian() * 10, 0,
                    140 + r.nextDouble() * 60, 0.7, rubbish[r.nextInt(rubbish.length)], 2);
        }
        for (int i = 0; i < count; i++) {
            double ox = i == 0 ? 0 : r.nextGaussian() * 34, oy = i == 0 ? 0 : r.nextGaussian() * 20;
            double[] t = core.leadTarget(target, 0.55, ox, oy);
            Strike splat = new Strike(0, 0, METEOR_RADIUS, false, PRODUCE_SLOW, 0, 0,
                    "Crash! A trash meteor - you're slowed!");
            double fall = 1.0 + i * 0.14;
            core.meteorAt(t[0], t[1], fall, BossCore.TRASH_PILE, splat);
            pendingPiles.add(new double[] { t[0], t[1], fall, produceKinds[r.nextInt(produceKinds.length)] });
        }
    }

    /** Each piece of rotten produce leaves a slowing pile where it lands. */
    private void updatePiles(double dt) {
        for (java.util.Iterator<double[]> it = pendingPiles.iterator(); it.hasNext(); ) {
            double[] p = it.next();
            p[2] -= dt;
            if (p[2] <= 0) {
                market.addTemporaryProp(new RottenPile(p[0], p[1], (int) p[3]));
                it.remove();
            }
        }
    }

    /** The shockwave ring spreads; it stuns the player (no damage) when its front passes their feet. */
    private void updateShockwave(double dt) {
        if (shockAge < 0) return;
        double prev = shockR;
        shockAge += dt;
        shockR = SHOCK_RADIUS * PixelCanvas.easeOut(shockAge / SHOCK_TIME);
        double px = target.centerX(), py = target.getY() + Player.H - 3;
        double d = Math.hypot(px - baseX(), (py - (baseY() - 2)) * 2);   // the ring is a flat ellipse
        if (d > prev && d <= shockR && d > 14 * size)
            core.strike(new Strike(px, py, 4, false, 0, SHOCK_STUN, 0, "The Fork Shockwave stunned you!"));
        java.util.Random r = fx.rng();
        if (r.nextDouble() < dt * 40) {         // dust kicked up along the ring
            double a = r.nextDouble() * Math.PI * 2;
            fx.add(BossParticles.PUFF, baseX() + Math.cos(a) * shockR, baseY() - 2 + Math.sin(a) * shockR * 0.5, 0,
                    Math.cos(a) * 10, Math.sin(a) * 5, 6, 0.5, dust[r.nextInt(dust.length)], 2);
        }
        if (shockAge >= SHOCK_TIME) shockAge = -1;
    }

    private void summonSoldiers(int count, Level level) {
        java.util.Random r = fx.rng();
        for (int i = 0; i < count; i++) {
            double a = Math.PI * (0.15 + 0.7 * (count == 1 ? 0.5 : i / (double) (count - 1)));   // across the front of the heap
            double sx = baseX() + Math.cos(a) * 30 * size, sy = baseY() + 4 + Math.sin(a) * 8;
            CanSoldier s = new CanSoldier(sx, sy, i + r.nextInt(3), core.phase() == 3 ? 46 : 40);
            soldiers.add(s);
            level.addNpc(s);
            fx.burst(BossParticles.PUFF, sx, sy, 2, 5, 20, 6, 0.5, dust);
            fx.burst(BossParticles.BIT, sx, sy, 4, 4, 30, 40, 0.9, rubbish);
        }
    }

    private void updateSoldiers(double dt, Level level) {
        for (java.util.Iterator<CanSoldier> it = soldiers.iterator(); it.hasNext(); ) {
            CanSoldier s = it.next();
            s.update(dt, target, level);
            if (s.collapsedNow())               // falls apart (no litter: it is the king's, not the market's)
                fx.burst(BossParticles.BIT, s.fx, s.fy, 4, 4, 25, 30, 0.8, rubbish);
            if (s.finished()) {
                level.removeNpc(s);
                it.remove();
            }
        }
    }

    /** Crown boomerang: wind-up, then it curves out past the player and back to the king's head. */
    private void updateCrown(double dt) {
        double since = time - crownThrowAt;
        if (!crownOut() && since >= CROWN_WIND && since - dt < CROWN_WIND) {   // let go, along the path shown
            crownAge = 0;
            crownHit = false;
        }
        if (!crownOut()) return;
        crownAge += dt;
        double u = Math.min(1, crownAge / CROWN_FLIGHT);
        double[] p = u < 0.5 ? bezier(cbSX, cbSY, cbCX, cbCY, cbTX, cbTY, PixelCanvas.easeOut(u * 2))
                : bezier(cbTX, cbTY, cbC2X, cbC2Y, headX(), baseY() + 6, PixelCanvas.easeIn((u - 0.5) * 2));
        cbX = p[0];
        cbY = p[1];
        cbZ = 10 + 46 * size * Math.abs(1 - 2 * u) * Math.abs(1 - 2 * u);    // low near the player, high at the head
        if (fx.rng().nextDouble() < dt * 25)
            fx.add(BossParticles.SPARK, cbX, cbY, cbZ, 0, 0, 0, 0.35, 0xFFE070, 1);
        if (u >= 1) {                           // back on its head
            crownAge = -1;
            if (crownAfterWarp) {
                crownAfterWarp = false;
                startWarp(market.art.pile.x, market.art.pile.y, true);   // home to the throne
            }
        }
    }

    // ---- royal warp
    private void startWarp(double tx, double ty, boolean back) {
        warpAt = time;
        warpX = tx;
        warpY = ty;
        warpBack = back;
        warpMoved = false;
        fx.burst(BossParticles.PUFF, baseX(), baseY(), 2, 10, 30, 6, 0.7, dust);
        fx.burst(BossParticles.BIT, baseX(), baseY(), 4, 8, 40, 50, 1.0, rubbish);
    }

    /** Sinks, moves the heap (and its solid body) while underground, rises; then throws the crown. */
    private void updateWarp() {
        double t = time - warpAt;
        if (t < 0 || warpAt < -90) return;
        if (!warpMoved && t >= WARP_SINK) {
            warpMoved = true;
            kx = warpX;
            ky = warpY;
            x = kx - 26 * SPRITE;
            y = ky - 20 * SPRITE;
            body.setPosition(-1000, body.getY());   // solid again once it has risen and you are clear
            bodyPending = true;
            fx.burst(BossParticles.PUFF, baseX(), baseY(), 2, 12, 36, 6, 0.8, dust);
            fx.burst(BossParticles.BIT, baseX(), baseY(), 4, 10, 50, 70, 1.2, rubbish);
        }
        if (warpMoved && t >= WARP_SINK + WARP_RISE) {
            warpAt = -99;
            if (!warpBack) {
                startSmoke();
                crownAfterWarp = true;
                startCrownThrow();
            }
        }
    }

    // ---- poison smoke
    /** Toxic fumes billow up around the heap where it just rose. */
    private void startSmoke() {
        smokeAge = 0;
        smokeX = baseX();
        smokeY = baseY() - 2;
        smokeHurt = 0;
        smokeWarned = false;
    }

    /** Harmless while it swells, then keeps the player slowed while their feet are inside (no damage). */
    private void updateSmoke(double dt) {
        if (smokeAge < 0) return;
        smokeAge += dt;
        smokeHurt = Math.max(0, smokeHurt - dt);
        double fade = smokeFade();
        java.util.Random r = fx.rng();
        if (r.nextDouble() < dt * 18 * fade) {   // fumes curling up inside the cloud
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * SMOKE_RADIUS * smokeSize();
            fx.add(BossParticles.PUFF, smokeX + Math.cos(a) * d, smokeY + Math.sin(a) * d * 0.5, 2 + r.nextDouble() * 6,
                    r.nextGaussian() * 4, 0, 6 + r.nextDouble() * 6, 1.1, smokeCols[r.nextInt(smokeCols.length)], 3);
        }
        if (smokeAge >= SMOKE_GROW && smokeHurt <= 0 && smokeAge < SMOKE_TIME - 0.4) {
            double px = target.centerX(), py = target.getY() + Player.H - 3;
            double d = Math.hypot(px - smokeX, (py - smokeY) * 2);   // the cloud is a flat ellipse
            if (d <= SMOKE_RADIUS) {
                smokeHurt = SMOKE_TICK;
                if (smokeWarned) target.applySlow(SMOKE_SLOW);   // quiet refresh, no toast spam
                else {
                    smokeWarned = true;
                    core.strike(new Strike(px, py, 4, false, SMOKE_SLOW, 0, 0, "Poison smoke! You're slowed!"));
                }
            }
        }
        if (smokeAge >= SMOKE_TIME) smokeAge = -1;
    }

    /** 0..1: swells in, then thins out over the last second. */
    private double smokeSize() { return PixelCanvas.easeOut(Math.min(1, smokeAge / SMOKE_GROW)); }
    private double smokeFade() { return 1 - PixelCanvas.span(smokeAge, SMOKE_TIME - 1.0, SMOKE_TIME); }

    /** The cloud: billowing green-purple puffs inside a dashed edge that shows exactly how far it reaches. */
    private void drawSmoke(Graphics2D g) {
        if (smokeAge < 0) return;
        Graphics2D gg = (Graphics2D) g.create();
        gg.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        double size = smokeSize(), fade = smokeFade();
        boolean armed = smokeAge >= SMOKE_GROW;
        double R = SMOKE_RADIUS * size;
        int cx = (int) Math.round(smokeX), cy = (int) Math.round(smokeY);
        gg.setColor(new Color(110, 160, 60, (int) (55 * fade)));
        gg.fillOval((int) Math.round(cx - R), (int) Math.round(cy - R / 2), (int) Math.round(R * 2), (int) Math.round(R));
        for (int i = 0; i < 9; i++) {           // slow-swirling puffs
            double a = i * Math.PI * 2 / 9 + time * (i % 2 == 0 ? 0.6 : -0.45);
            double d = R * (0.35 + 0.4 * ((i * 37) % 10) / 10.0);
            double pr = R * (0.32 + 0.08 * Math.sin(time * 2 + i));
            double px = cx + Math.cos(a) * d, py = cy + Math.sin(a) * d * 0.5 - 6 - 3 * Math.sin(time * 1.5 + i);
            int col = smokeCols[i % smokeCols.length];
            gg.setColor(new Color((col >> 16) & 0xFF, (col >> 8) & 0xFF, col & 0xFF, (int) (70 * fade)));
            gg.fillOval((int) Math.round(px - pr), (int) Math.round(py - pr * 0.6), (int) Math.round(pr * 2), (int) Math.round(pr * 1.2));
        }
        double pulse = 0.6 + 0.4 * Math.sin(time * (armed ? 10 : 20));
        gg.setStroke(new java.awt.BasicStroke(1.3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND,
                1f, new float[] { 4f, 3f }, (float) (time * 8)));
        gg.setColor(armed ? new Color(150, 220, 70, (int) (200 * fade * pulse)) : new Color(255, 190, 60, (int) (200 * pulse)));
        gg.drawOval((int) Math.round(cx - R), (int) Math.round(cy - R / 2), (int) Math.round(R * 2), (int) Math.round(R));
        gg.dispose();
    }

    /** Re-enables the heap's solid body once it stands and the player is not inside it. */
    private void updateBody(Player p) {
        if (!bodyPending || warping()) return;
        Rectangle2D.Double foot = new Rectangle2D.Double(kx - 17, ky - 13, 33, 15);
        if (foot.intersects(Level3Market.playerFeet(p, p.getY()))) return;
        body.setPosition((int) Math.floor(kx - 17), (int) Math.floor(ky - 13));
        bodyPending = false;
    }

    /** A clear spot 46-64 px from the player for the heap to rise on, or null. */
    private double[] warpSpotNear(Player p, Level level) {
        java.util.Random r = fx.rng();
        double px = p.centerX(), py = p.getY() + Player.H - 3;
        double ox = body.getX(), oy = body.getY();
        body.setPosition(-1000, oy);            // its own body must not block the search
        try {
            for (int i = 0; i < 32; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 46 + r.nextDouble() * 18;
                double cx = px + Math.cos(a) * d, cy = py + Math.sin(a) * d * 0.7;
                if (cx < 34 || cx > WORLD_W - 34 || cy < 70 || cy > WORLD_H - 14) continue;
                Rectangle2D.Double foot = new Rectangle2D.Double(cx - 21, cy - 17, 41, 23);
                if (level.isBlocked(foot) || foot.intersects(Level3Market.playerFeet(p, p.getY()))) continue;
                boolean clear = true;
                for (Garbage g : market.getGarbage()) if (foot.intersects(g.bounds())) { clear = false; break; }
                for (TrashBin b : market.getBins()) if (Math.hypot(b.centerX() - cx, b.centerY() - cy) < 36) { clear = false; break; }
                if (clear) return new double[] { cx, cy };
            }
            return null;
        } finally {
            body.setPosition(ox, oy);
        }
    }

    /**
     * Starts the crown wind-up and plans its path right away, aimed at where the player stands
     * now, so the dashed line shows exactly where it will fly while there is time to move.
     */
    private void startCrownThrow() {
        crownThrowAt = time;
        cbSX = headX();
        cbSY = baseY() + 6;
        double px = target.centerX(), py = target.getY() + Player.H - 3;
        double dx = px - cbSX, dy = py - cbSY, d = Math.max(1, Math.hypot(dx, dy));
        cbTX = Math.max(8, Math.min(WORLD_W - 8, px + dx / d * 34));
        cbTY = Math.max(8, Math.min(WORLD_H - 8, py + dy / d * 34));
        // the way out passes right through where the player stood
        cbCX = 2 * px - (cbSX + cbTX) / 2;
        cbCY = 2 * py - (cbSY + cbTY) / 2;
        double nx = -dy / d, ny = dx / d, bend = 50;
        cbC2X = (cbSX + cbTX) / 2 - nx * bend;  // and it swings back on a wide curve
        cbC2Y = (cbSY + cbTY) / 2 - ny * bend;
    }

    /** The crown's planned path as a dashed line: out in red, the way back fainter. */
    private void drawCrownPath(Graphics2D g) {
        double since = time - crownThrowAt;
        boolean winding = !crownOut() && since >= 0 && since < CROWN_WIND;
        if (!winding && !crownOut()) return;
        double u = crownOut() ? Math.min(1, crownAge / CROWN_FLIGHT) : 0;
        double fade = crownOut() ? 0.55 : Math.min(1, since / 0.2);
        double pulse = 0.65 + 0.35 * Math.sin(time * 20);
        Graphics2D gg = (Graphics2D) g.create();
        gg.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        gg.setStroke(new java.awt.BasicStroke(1.4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND,
                1f, new float[] { 4f, 3f }, (float) (time * 12)));
        int n = 24;
        if (u < 0.5) {                          // the way out (only the part still ahead of the crown)
            java.awt.geom.Path2D.Double out = new java.awt.geom.Path2D.Double();
            double from = u * 2;
            for (int i = 0; i <= n; i++) {
                double t = from + (1 - from) * i / (double) n;
                double[] q = bezier(cbSX, cbSY, cbCX, cbCY, cbTX, cbTY, t);
                if (i == 0) out.moveTo(q[0], q[1]); else out.lineTo(q[0], q[1]);
            }
            gg.setColor(new Color(255, 70, 50, (int) (220 * fade * pulse)));
            gg.draw(out);
        }
        java.awt.geom.Path2D.Double back = new java.awt.geom.Path2D.Double();
        double from = u < 0.5 ? 0 : (u - 0.5) * 2;
        for (int i = 0; i <= n; i++) {
            double t = from + (1 - from) * i / (double) n;
            double[] q = bezier(cbTX, cbTY, cbC2X, cbC2Y, headX(), baseY() + 6, t);
            if (i == 0) back.moveTo(q[0], q[1]); else back.lineTo(q[0], q[1]);
        }
        gg.setColor(new Color(255, 190, 80, (int) (140 * fade)));
        gg.draw(back);
        if (winding) {                          // marks the far end of the throw
            gg.setStroke(new java.awt.BasicStroke(1.2f));
            gg.setColor(new Color(255, 70, 50, (int) (200 * fade * pulse)));
            gg.drawOval((int) Math.round(cbTX - 6), (int) Math.round(cbTY - 3), 12, 6);
        }
        gg.dispose();
    }

    private double[] bezier(double x0, double y0, double cx, double cy, double x1, double y1, double t) {
        double m = 1 - t;
        return new double[] { m * m * x0 + 2 * m * t * cx + t * t * x1, m * m * y0 + 2 * m * t * cy + t * t * y1 };
    }

    private void updateDefeat(double dt) {
        double d = deathTime() / KING_DEFEAT;
        double gx = baseX(), gy = baseY();
        java.util.Random r = fx.rng();
        if (!crownFlying && d >= 0.14) {
            crownFlying = true;
            boolean thrown = crownOut();        // a crown in mid-flight just drops from where it is
            crX = thrown ? cbX : gx;
            crY = thrown ? cbY : gy;
            crZ = thrown ? cbZ : 56 * size;
            crownAge = -1;
            crVX = (r.nextBoolean() ? 1 : -1) * (30 + r.nextDouble() * 15);
            crVZ = 95;
            crSpin = Math.signum(crVX) * 9;
        }
        if (crownFlying) {
            crVZ -= 230 * dt;
            crX += crVX * dt;
            crZ += crVZ * dt;
            crRot += crSpin * dt;
            if (crZ <= 0) {
                crZ = 0;
                if (crVZ < -50) { crVZ = -crVZ * 0.35; crVX *= 0.5; crSpin *= 0.4; }
                else { crVZ = 0; crVX = 0; crSpin = 0; crRot = Math.round(crRot / Math.PI) * Math.PI; }
            }
        }
        if (d > 0.2 && d < 0.7 && r.nextDouble() < dt * 14)   // air hissing out of the bag
            fx.add(BossParticles.PUFF, gx + r.nextGaussian() * 10 * size, gy - 4, 26 * size * (1 - d), r.nextGaussian() * 18, 0,
                    8, 0.7, steam[r.nextInt(steam.length)], 2);
        if (d >= 0.7 && d - dt / KING_DEFEAT < 0.7)
            for (int i = 0; i < 16; i++)
                fx.add(BossParticles.SPARK, gx + r.nextGaussian() * 18 * size, gy - 4, 2 + r.nextDouble() * 18,
                        r.nextGaussian() * 4, 0, 6 + r.nextDouble() * 10, 0.8 + r.nextDouble() * 0.8,
                        r.nextBoolean() ? 0xFFFFFF : 0xFFF2A0, 1);
    }

    // ------------------------------------------------------------ drawing
    /**
     * Picks the sheet frame for what the king is doing (the most important action wins), and the
     * white flash, red rage tint and sideways shake to lay over it.
     */
    private void pickFrame() {
        double t = time, a = age();
        WasteKingSprites.Clip c = WasteKingSprites.Clip.IDLE;
        double u = t / WasteKingSprites.IDLE_LOOP;
        int variant = crownOut() ? WasteKingSprites.BALD : WasteKingSprites.CROWN;
        flash = shakeX = 0;
        rage = 0;
        if (core.phase() == 3 && isDangerous()) rage = 0.25 + 0.1 * Math.sin(t * 6);     // enraged: simmering
        if (crownOut()) rage = Math.max(rage, 0.35);                                     // bald and furious
        double w = (t - waveAt) / 1.6, sm = (t - summonAt) / SUMMON_TIME, cw = (t - crownThrowAt) / (CROWN_WIND + 0.3);
        double an = (t - angryAt) / KING_ANGRY, h = (t - hurtAt) / KING_HURT;

        if (evo.active()) {                           // sags into its heap, then rises roaring in its new form
            c = WasteKingSprites.Clip.EVOLVE;
            u = evo.time() / BossEvolution.TIME;
            variant = 0;
            rage = 0;
        } else if (defeatAt >= 0) {                   // collapse
            c = WasteKingSprites.Clip.DEFEAT;
            u = Math.min(1, deathTime() / KING_DEFEAT);
            double shudder = 1 - PixelCanvas.span(u, 0.12, 0.25);
            shakeX = Math.sin(t * 60) * 1.4 * shudder;
            flash = shudder * (Math.sin(t * 40) > 0 ? 0.5 : 0);
            rage = 0;
        } else if (a < KING_RISE || warping()) {      // rising (or warping): roaring, arms up
            c = WasteKingSprites.Clip.RISE;
            u = Math.min(PixelCanvas.clamp01(a / KING_RISE), warpEmerge());
            variant = 0;
        } else if (h >= 0 && h < 1) {                 // hit flinch
            c = WasteKingSprites.Clip.HURT;
            u = h;
            flash = Math.max(0, 1 - h * 3);
        } else if (an >= 0 && an < 1) {               // produce throw / sceptre slam
            c = WasteKingSprites.Clip.ANGRY;
            u = an;
            double fury = Math.sin(Math.min(1, an / 0.9) * Math.PI);
            rage = Math.max(rage, 0.7 * fury * (0.75 + 0.25 * Math.sin(t * 25)));
        } else if (cw >= 0 && cw < 1) {               // crown boomerang: grabs it and hurls it
            c = WasteKingSprites.Clip.CROWN_THROW;
            u = cw;
            variant = 0;
        } else if (sm >= 0 && sm < 1) {               // royal decree
            c = WasteKingSprites.Clip.DECREE;
            u = sm;
        } else if (a < KING_RISE + 0.7) {             // springy landing
            c = WasteKingSprites.Clip.LAND;
            u = (a - KING_RISE) / 0.7;
            variant = 0;
        } else if (w >= 0 && w < 1) {                 // royal wave
            c = WasteKingSprites.Clip.WAVE;
            u = w;
        } else {                                      // idle; its eyes follow the player
            variant = crownOut() ? WasteKingSprites.IDLE_BALD
                    : lookX < -0.33 ? WasteKingSprites.IDLE_LEFT
                    : lookX > 0.33 ? WasteKingSprites.IDLE_RIGHT : WasteKingSprites.IDLE_AHEAD;
        }
        if (core.healFlash() > 0 && !evo.active()) rage = Math.max(rage, core.healFlash() / 0.45 * 0.4);   // gulps up new trash
        clip = c;
        clipU = u;
        clipVariant = variant;
    }

    @Override public int sortY() { return (int) Math.round(ky); }

    @Override public void draw(Graphics2D g) {
        if (!isGone()) {
            pickFrame();
            WasteKingSprites.paint(canvas, form, clip, clipVariant, clipU);
            if (flash > 0) canvas.tint(0xFFFFFF, Math.min(1, flash) * 0.85);
            if (rage > 0) canvas.tint(0xFF2A1A, rage * 0.28);
            if (evo.active()) evo.tint(canvas, evolveGlow[Math.max(2, evo.target())], time);
            if (defeatAt >= 0) canvas.fade(1 - PixelCanvas.span(deathTime(), KING_DEFEAT, KING_DEFEAT + KING_FADE));
            canvas.drawTo(g, baseX() + evo.shake(time) + shakeX, baseY(), WasteKingSprites.AX, WasteKingSprites.GROUND, 1,
                    Math.max(0.2, size) / WasteKingSprites.SIZE);
            if (evo.active()) {
                int hot = evolveGlow[Math.max(2, evo.target())];
                evo.drawVortex(g, baseX(), baseY() - 30 * size, baseY(), 46 * size, rubbish, hot, time);
                evo.drawShockwave(g, baseX(), baseY(), 70);
            }
        }
        fx.draw(g);
        if (crownFlying && !isGone()) {
            drawCrown(g, crX, crY, crZ, crRot, 1 - PixelCanvas.span(deathTime(), KING_DEFEAT, KING_DEFEAT + KING_FADE), 1);
        }
    }

    private void drawCrown(Graphics2D g, double x, double y, double z, double rot, double alpha, double scale) {
        WasteKingSprites.paintCrown(crownCanvas, form, rot);
        crownCanvas.fade(alpha);
        int sw = (int) Math.round(12 * scale);
        g.setColor(new Color(0, 0, 0, (int) (60 * alpha)));
        g.fillOval((int) Math.round(x - sw / 2.0), (int) Math.round(y - 2), sw, 4);
        crownCanvas.drawTo(g, x, y - z, WasteKingSprites.CROWN_AX, WasteKingSprites.CROWN_AY, 1,
                size * scale / WasteKingSprites.CROWN_SIZE);
    }

    /** Shockwave ring, the crown in flight, and the shared effects, above everything. */
    @Override public void drawEffects(Graphics2D g) {
        if (shockAge >= 0) {
            Graphics2D gg = (Graphics2D) g.create();
            gg.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            double k = shockAge / SHOCK_TIME;
            int r = (int) Math.round(shockR), cx = (int) Math.round(baseX()), cy = (int) Math.round(baseY() - 2);
            gg.setStroke(new java.awt.BasicStroke(4f));
            gg.setColor(new Color(230, 170, 60, (int) (150 * (1 - k))));
            gg.drawOval(cx - r, cy - r / 2, r * 2, r);
            gg.setStroke(new java.awt.BasicStroke(1.2f));
            gg.setColor(new Color(255, 245, 200, (int) (230 * (1 - k))));
            gg.drawOval(cx - r, cy - r / 2, r * 2, r);
            gg.dispose();
        }
        drawSmoke(g);
        if (defeatAt < 0) drawCrownPath(g);
        if (crownOut()) drawCrown(g, cbX, cbY, cbZ, time * 9, 1, CROWN_SCALE);
        core.drawEffects(g, baseX(), baseY() - 62 * size);
    }
}
