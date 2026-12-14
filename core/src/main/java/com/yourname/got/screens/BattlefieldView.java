package com.yourname.got.screens;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;
import com.yourname.got.logic.util.BattleEvent;
import com.yourname.got.logic.util.EventArmyMove;
import com.yourname.got.logic.util.EventArmyState;
import com.yourname.got.logic.util.EventBattleSetup;
import com.yourname.got.logic.util.EventBuildingDestroyed;
import com.yourname.got.logic.util.EventBuildingFocus;
import com.yourname.got.logic.util.EventHeroDuel;
import com.yourname.got.logic.util.EventStrike;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Tactical battle replay map: renders the defender's stronghold, animated unit formations
 * (infantry shield wall, archers, cavalry flanks, hero aura), arcing arrow volleys, tower bolts,
 * melee slash arcs, live target HP bars, explosions, burning ruins with smoke, camera shake,
 * and hero duel banners.
 */
public class BattlefieldView extends Group {
    public interface IconProvider {
        Drawable icon(String buildingName, int level);
    }

    private static final int CELLS = 13;

    private final Skin skin;
    private final IconProvider icons;
    private final float cell;
    private final Drawable white;
    private final Random rng = new Random(42);

    // Sub-layers for clean z-ordering and camera shake
    private final Group world = new Group();
    private final Group buildingLayer = new Group();
    private final Group armyLayer = new Group();
    private final Group fxLayer = new Group();

    private final Map<String, Image> pieces = new HashMap<>();
    private final List<int[]> towerTiles = new ArrayList<>();
    private final List<float[]> burningRuins = new ArrayList<>();
    private final List<Actor> transients = new ArrayList<>();

    private final ArmyFormation attackers;
    private final ArmyFormation garrison;

    // Target reticle & structure HP bar
    private final Group focusReticle = new Group();
    private int focusX = -1, focusY = -1;
    private String focusKey = null;
    private long focusMaxHp = 0;
    private final Group hpBarGroup = new Group();
    private final Image hpBarFill;

    // Phase banner at top of battlefield
    private final Label phaseBanner;
    private final Image phaseBg;

    // Active projectiles, slashes, shockwaves & particles
    private final List<Projectile> projectiles = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<SlashFx> slashes = new ArrayList<>();

    private int garrisonX = CELLS / 2, garrisonY = CELLS / 2;
    private float speed = 1f;
    private float time = 0f;
    private float smokeTimer = 0f;
    private float shakeTime = 0f;
    private float shakeIntensity = 0f;

    public BattlefieldView(Skin skin, IconProvider icons, float cell) {
        this.skin = skin;
        this.icons = icons;
        this.cell = cell;
        this.white = skin.newDrawable("white", Color.WHITE);

        float size = CELLS * cell;
        setSize(size, size);
        setTouchable(Touchable.disabled);

        world.setSize(size, size);
        buildingLayer.setSize(size, size);
        armyLayer.setSize(size, size);
        fxLayer.setSize(size, size);

        // Tactical terrain layer (checkerboard grass + perimeter stone walls)
        world.addActor(new TerrainActor(size));
        world.addActor(buildingLayer);
        world.addActor(armyLayer);
        world.addActor(fxLayer);
        // Custom particle/projectile renderer sits on top of armies & buildings
        world.addActor(new EffectsActor(size));
        addActor(world);

        // Create formations AFTER skin & cell are initialized
        this.attackers = new ArmyFormation(true, new Color(1.00f, 0.48f, 0.14f, 1f));
        this.garrison = new ArmyFormation(false, new Color(0.24f, 0.76f, 1.00f, 1f));

        // Build target reticle (4 glowing golden corner brackets)
        buildFocusReticle();
        focusReticle.setVisible(false);
        fxLayer.addActor(focusReticle);

        // Build live building HP bar
        Image hpBg = new Image(skin.newDrawable("white", new Color(0.08f, 0.08f, 0.10f, 0.90f)));
        hpBg.setSize(cell * 1.1f, 6f);
        hpBarFill = new Image(skin.newDrawable("white", new Color(0.95f, 0.28f, 0.20f, 1f)));
        hpBarFill.setBounds(1f, 1f, cell * 1.1f - 2f, 4f);
        hpBarGroup.addActor(hpBg);
        hpBarGroup.addActor(hpBarFill);
        hpBarGroup.setSize(cell * 1.1f, 6f);
        hpBarGroup.setVisible(false);
        fxLayer.addActor(hpBarGroup);

        // Phase status banner along top edge (does not shake)
        phaseBg = new Image(skin.newDrawable("white", new Color(0.05f, 0.06f, 0.09f, 0.78f)));
        phaseBg.setBounds(0f, size - 22f, size, 22f);
        phaseBg.setVisible(false);
        addActor(phaseBg);

        phaseBanner = new Label("", skin);
        phaseBanner.setFontScale(0.62f);
        phaseBanner.setColor(new Color(1f, 0.88f, 0.42f, 1f));
        phaseBanner.setAlignment(Align.center);
        phaseBanner.setBounds(4f, size - 22f, size - 8f, 22f);
        phaseBanner.setVisible(false);
        addActor(phaseBanner);
    }

    private void buildFocusReticle() {
        float s = cell + 6f;
        float b = Math.max(5f, cell * 0.25f);
        float t = 2.5f;
        Color gold = new Color(1f, 0.88f, 0.20f, 0.95f);
        // Bottom-left
        addBracket(0, 0, b, t, gold);
        addBracket(0, 0, t, b, gold);
        // Bottom-right
        addBracket(s - b, 0, b, t, gold);
        addBracket(s - t, 0, t, b, gold);
        // Top-left
        addBracket(0, s - t, b, t, gold);
        addBracket(0, s - b, t, b, gold);
        // Top-right
        addBracket(s - b, s - t, b, t, gold);
        addBracket(s - t, s - b, t, b, gold);
        focusReticle.setSize(s, s);
    }

    private void addBracket(float x, float y, float w, float h, Color c) {
        Image img = new Image(skin.newDrawable("white", c));
        img.setBounds(x, y, w, h);
        focusReticle.addActor(img);
    }

    /** The replay speed, so walking and projectile animations keep up with playback. */
    public void setPlaybackSpeed(float speed) {
        this.speed = Math.max(0.5f, speed);
    }

    public void handle(BattleEvent event) {
        if (event instanceof EventBattleSetup setup) {
            setup(setup);
        } else if (event instanceof EventBuildingFocus f) {
            focus(f.x, f.y, f.name);
        } else if (event instanceof EventBuildingDestroyed d) {
            destroyed(d);
        } else if (event instanceof EventArmyMove m) {
            move(m);
        } else if (event instanceof EventArmyState st) {
            state(st);
        } else if (event instanceof EventStrike strike) {
            strike(strike);
        } else if (event instanceof EventHeroDuel duel) {
            heroDuel(duel);
        }
    }

    /** Resets the battlefield (used when the timeline slider jumps to another moment). */
    public void reset() {
        for (Image old : pieces.values()) old.remove();
        pieces.clear();
        towerTiles.clear();
        burningRuins.clear();
        clearFocus();
        for (Actor a : transients) a.remove();
        transients.clear();
        projectiles.clear();
        particles.clear();
        slashes.clear();
        attackers.reset();
        garrison.reset();
        phaseBanner.setVisible(false);
        phaseBg.setVisible(false);
        shakeTime = 0f;
        world.setPosition(0f, 0f);
    }

    private void ensureMarkers() {
        if (attackers.getParent() == null) armyLayer.addActor(attackers);
        if (garrison.getParent() == null) {
            garrison.setPosition(px(garrisonY), py(garrisonX));
            armyLayer.addActor(garrison);
        }
    }

    private void showPhase(String text) {
        if (text == null || text.isEmpty()) return;
        phaseBanner.setText(text);
        phaseBanner.setVisible(true);
        phaseBg.setVisible(true);
    }

    private void triggerShake(float intensity, float duration) {
        if (speed >= 50f) return; // skip camera shake while seeking/skipping
        shakeIntensity = Math.max(shakeIntensity, intensity);
        shakeTime = Math.max(shakeTime, duration);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        float simDelta = Math.min(delta, 0.05f) * Math.min(speed, 10f);
        time += simDelta;

        // Camera shake
        if (shakeTime > 0f) {
            shakeTime = Math.max(0f, shakeTime - delta);
            float mag = shakeIntensity * Math.min(1f, shakeTime * 4f);
            world.setPosition((rng.nextFloat() * 2f - 1f) * mag, (rng.nextFloat() * 2f - 1f) * mag);
            if (shakeTime <= 0f) world.setPosition(0f, 0f);
        }

        // Update projectiles
        for (Iterator<Projectile> it = projectiles.iterator(); it.hasNext(); ) {
            Projectile pr = it.next();
            pr.t += simDelta / pr.duration;
            if (pr.t >= 1f) {
                spawnImpactSparks(pr.tx, pr.ty, pr.color, pr.heavy ? 10 : 4);
                it.remove();
            }
        }

        // Update melee slashes
        for (Iterator<SlashFx> it = slashes.iterator(); it.hasNext(); ) {
            SlashFx sl = it.next();
            sl.age += simDelta;
            if (sl.age >= sl.life) it.remove();
        }

        // Update particles
        for (Iterator<Particle> it = particles.iterator(); it.hasNext(); ) {
            Particle pt = it.next();
            pt.age += simDelta;
            if (pt.age >= pt.life) {
                it.remove();
                continue;
            }
            pt.x += pt.vx * simDelta;
            pt.y += pt.vy * simDelta;
            pt.vy += pt.gravity * simDelta;
        }

        // Ambient smoke & embers rising from destroyed buildings
        if (!burningRuins.isEmpty() && speed < 50f) {
            smokeTimer += simDelta;
            if (smokeTimer >= 0.14f) {
                smokeTimer = 0f;
                for (float[] pos : burningRuins) {
                    if (particles.size() > 260) break;
                    // Smoke puff
                    particles.add(new Particle(
                        pos[0] + (rng.nextFloat() - 0.5f) * cell * 0.5f,
                        pos[1] + cell * 0.35f,
                        (rng.nextFloat() - 0.5f) * 10f,
                        16f + rng.nextFloat() * 14f,
                        0f,
                        5f + rng.nextFloat() * 5f,
                        0.9f + rng.nextFloat() * 0.6f,
                        new Color(0.16f, 0.16f, 0.18f, 0.55f)
                    ));
                    // Occasional orange ember
                    if (rng.nextFloat() < 0.45f) {
                        particles.add(new Particle(
                            pos[0] + (rng.nextFloat() - 0.5f) * cell * 0.4f,
                            pos[1] + cell * 0.25f,
                            (rng.nextFloat() - 0.5f) * 18f,
                            24f + rng.nextFloat() * 20f,
                            0f,
                            2.5f + rng.nextFloat() * 2f,
                            0.55f + rng.nextFloat() * 0.4f,
                            new Color(1.0f, 0.45f + rng.nextFloat() * 0.35f, 0.10f, 0.95f)
                        ));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ event handlers
    private void setup(EventBattleSetup setup) {
        for (Image old : pieces.values()) old.remove();
        pieces.clear();
        towerTiles.clear();
        burningRuins.clear();
        clearFocus();

        for (EventBattleSetup.Piece p : setup.pieces) {
            String lower = p.name == null ? "" : p.name.toLowerCase();
            if (lower.contains("castle")) {
                garrisonX = p.x;
                garrisonY = p.y;
            }
            if (lower.contains("tower")) {
                towerTiles.add(new int[]{p.x, p.y});
            }
            Drawable icon = icons.icon(p.name, p.level);
            Image image = new Image(icon != null ? icon : skin.newDrawable("white", Color.GRAY));
            image.setSize(cell - 2f, cell - 2f);
            image.setPosition(px(p.y) + 1f, py(p.x) + 1f);
            buildingLayer.addActor(image);
            pieces.put(key(p.x, p.y), image);
        }
        showPhase("Battlefield Ready");
    }

    private void state(EventArmyState st) {
        ensureMarkers();
        attackers.update(st.attackers, st.heroName != null && st.heroHealth > 0);
        garrison.update(st.defenders, false);
        if (st.label != null && !st.label.isEmpty()) showPhase(st.label);

        // Update miniature building HP bar if fighting a focused building
        if (st.structureName != null && st.structureHealth > 0 && focusX >= 0) {
            focusMaxHp = Math.max(focusMaxHp, st.structureHealth);
            float frac = MathUtils.clamp((float) st.structureHealth / Math.max(1L, focusMaxHp), 0f, 1f);
            hpBarFill.setWidth((cell * 1.1f - 2f) * frac);
            hpBarGroup.setPosition(px(focusY) - cell * 0.05f, py(focusX) + cell + 3f);
            hpBarGroup.setVisible(true);
        } else if (st.structureName == null) {
            hpBarGroup.setVisible(false);
        }
    }

    private void move(EventArmyMove m) {
        ensureMarkers();
        if (m.note != null && !m.note.isEmpty()) showPhase(m.note);
        float tx = px(m.toY), ty = py(m.toX);
        attackers.setVisible(true);
        if (m.fromX < 0) {
            float left = tx, right = getWidth() - tx, bottom = ty, top = getHeight() - ty;
            float min = Math.min(Math.min(left, right), Math.min(bottom, top));
            float sx = tx, sy = ty;
            if (min == left) sx = -cell;
            else if (min == right) sx = getWidth();
            else if (min == bottom) sy = -cell;
            else sy = getHeight();
            attackers.setPosition(sx, sy);
        }
        attackers.clearActions();
        float dur = Math.max(0.05f, 0.7f / speed);
        attackers.addAction(Actions.moveTo(tx, ty, dur, Interpolation.smooth));
    }

    private void strike(EventStrike e) {
        ensureMarkers();
        float atkCx = attackers.getX() + cell / 2f;
        float atkCy = attackers.getY() + cell / 2f;
        float defCx = garrison.getX() + cell / 2f;
        float defCy = garrison.getY() + cell / 2f;

        float fromX, fromY, toX, toY;
        Color color;

        if (e.byAttacker) {
            fromX = atkCx;
            fromY = atkCy;
            if (e.x >= 0) {
                toX = px(e.y) + cell / 2f;
                toY = py(e.x) + cell / 2f;
            } else {
                toX = defCx;
                toY = defCy;
            }
            color = new Color(1.00f, 0.58f, 0.16f, 1f);
            attackers.lungeToward(toX, toY);
            if (e.x < 0) garrison.hitFlash();
        } else {
            toX = atkCx;
            toY = atkCy;
            if ("TOWER".equals(e.kind) && !towerTiles.isEmpty()) {
                int[] nearest = nearestTower(atkCx, atkCy);
                fromX = px(nearest[1]) + cell / 2f;
                fromY = py(nearest[0]) + cell / 2f;
                color = new Color(1.00f, 0.88f, 0.22f, 1f);
            } else {
                fromX = defCx;
                fromY = defCy;
                color = new Color(0.38f, 0.84f, 1.00f, 1f);
                garrison.lungeToward(toX, toY);
            }
            attackers.hitFlash();
        }

        // Spawn combat VFX (skipped during instant timeline seek)
        if (speed < 50f) {
            String kind = e.kind == null ? "MELEE" : e.kind;
            if ("ARCHER".equals(kind) || "WALL_ARCHERS".equals(kind)) {
                int volley = 7;
                for (int i = 0; i < volley; i++) {
                    float ox = (rng.nextFloat() - 0.5f) * cell * 0.6f;
                    float oy = (rng.nextFloat() - 0.5f) * cell * 0.6f;
                    projectiles.add(new Projectile(
                        fromX + ox, fromY + oy,
                        toX + (rng.nextFloat() - 0.5f) * cell * 0.5f,
                        toY + (rng.nextFloat() - 0.5f) * cell * 0.5f,
                        cell * (1.2f + rng.nextFloat() * 0.5f),
                        0.32f + rng.nextFloat() * 0.12f,
                        e.byAttacker ? new Color(1f, 0.90f, 0.55f, 1f) : new Color(0.55f, 0.95f, 1f, 1f),
                        false
                    ));
                }
            } else if ("TOWER".equals(kind) || "SHIP".equals(kind)) {
                for (int i = 0; i < 3; i++) {
                    projectiles.add(new Projectile(
                        fromX, fromY + cell * 0.25f,
                        toX + (rng.nextFloat() - 0.5f) * cell * 0.4f,
                        toY + (rng.nextFloat() - 0.5f) * cell * 0.4f,
                        cell * 0.9f,
                        0.28f + i * 0.05f,
                        new Color(1.0f, 0.72f, 0.18f, 1f),
                        true
                    ));
                }
                triggerShake(2.5f, 0.18f);
            } else {
                // Melee / Army / Garrison clash: bright sword slash + sparks
                slashes.add(new SlashFx(toX, toY, rng.nextFloat() * 180f, cell * 0.95f, color, 0.26f));
                spawnImpactSparks(toX, toY, color, 6);
                if (e.amount >= 250) triggerShake(2.2f, 0.14f);
            }

            // Floating damage number
            String text = ("TOWER".equals(kind) ? "Tower " : "") + "-" + e.amount;
            Label floater = new Label(text, skin);
            floater.setFontScale(0.58f);
            floater.setColor(color);
            floater.pack();
            floater.setPosition(toX - floater.getWidth() / 2f + (rng.nextFloat() - 0.5f) * 14f, toY + cell * 0.3f);
            floater.addAction(Actions.sequence(
                Actions.parallel(Actions.moveBy(0f, 28f, 0.9f / speed), Actions.fadeOut(0.9f / speed)),
                Actions.removeActor()
            ));
            fxLayer.addActor(floater);
            transients.add(floater);
        }
    }

    private void focus(int x, int y, String buildingName) {
        focusX = x;
        focusY = y;
        focusKey = key(x, y);
        focusMaxHp = 0;
        focusReticle.setPosition(px(y) - 3f, py(x) - 3f);
        focusReticle.setVisible(true);
        focusReticle.clearActions();
        focusReticle.addAction(Actions.forever(Actions.sequence(
            Actions.alpha(0.35f, 0.35f),
            Actions.alpha(1.00f, 0.35f)
        )));
        if (buildingName != null) showPhase("Target: " + buildingName);
    }

    private void clearFocus() {
        focusX = -1;
        focusY = -1;
        focusKey = null;
        focusMaxHp = 0;
        focusReticle.clearActions();
        focusReticle.setVisible(false);
        hpBarGroup.setVisible(false);
    }

    private void destroyed(EventBuildingDestroyed d) {
        if (key(d.x, d.y).equals(focusKey)) clearFocus();

        float cx = px(d.y) + cell / 2f;
        float cy = py(d.x) + cell / 2f;
        burningRuins.add(new float[]{cx, cy});

        Image piece = pieces.get(key(d.x, d.y));
        if (piece != null) {
            piece.setColor(0.32f, 0.14f, 0.12f, 0.88f);
        }

        // Ruin marker on the destroyed tile
        Label xMark = new Label("X", skin);
        xMark.setFontScale(0.85f);
        xMark.setColor(new Color(1f, 0.25f, 0.18f, 0.95f));
        xMark.pack();
        xMark.setPosition(cx - xMark.getWidth() / 2f, cy - xMark.getHeight() / 2f);
        fxLayer.addActor(xMark);
        transients.add(xMark);

        if (speed < 50f) {
            // Fiery explosion burst + camera shake
            triggerShake(6.5f, 0.35f);
            spawnExplosion(cx, cy);

            if (d.lootType != null && d.lootAmount > 0) {
                Label loot = new Label("+" + d.lootAmount + " " + d.lootType, skin);
                loot.setFontScale(0.68f);
                loot.setColor(new Color(1f, 0.88f, 0.25f, 1f));
                loot.pack();
                loot.setPosition(cx - loot.getWidth() / 2f, cy + cell * 0.4f);
                loot.addAction(Actions.sequence(
                    Actions.parallel(Actions.moveBy(0f, 36f, 1.5f / speed), Actions.fadeOut(1.5f / speed)),
                    Actions.removeActor()
                ));
                fxLayer.addActor(loot);
                transients.add(loot);
            }
        }
    }

    private void heroDuel(EventHeroDuel duel) {
        showPhase("HERO DUEL: " + duel.attackerHero + " vs " + duel.defenderHero);
        if (speed >= 50f) return;

        float cx = px(garrisonY) + cell / 2f;
        float cy = py(garrisonX) + cell / 2f;
        triggerShake(7.5f, 0.45f);
        slashes.add(new SlashFx(cx, cy, 45f, cell * 1.8f, Color.GOLD, 0.65f));
        slashes.add(new SlashFx(cx, cy, 135f, cell * 1.8f, Color.GOLD, 0.65f));
        spawnExplosion(cx, cy);

        String winner = duel.attackerWon ? duel.attackerHero : duel.defenderHero;
        Label banner = new Label("HERO DUEL!\n" + winner + " WINS!", skin);
        banner.setFontScale(0.88f);
        banner.setAlignment(Align.center);
        banner.setColor(Color.GOLD);
        banner.pack();
        banner.setPosition((getWidth() - banner.getWidth()) / 2f, getHeight() * 0.52f);
        banner.addAction(Actions.sequence(
            Actions.delay(1.2f / speed),
            Actions.parallel(Actions.moveBy(0f, 24f, 0.7f / speed), Actions.fadeOut(0.7f / speed)),
            Actions.removeActor()
        ));
        fxLayer.addActor(banner);
        transients.add(banner);
    }

    private int[] nearestTower(float x, float y) {
        int[] best = towerTiles.get(0);
        float bestD2 = Float.MAX_VALUE;
        for (int[] t : towerTiles) {
            float dx = (px(t[1]) + cell / 2f) - x;
            float dy = (py(t[0]) + cell / 2f) - y;
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = t;
            }
        }
        return best;
    }

    private void spawnImpactSparks(float x, float y, Color c, int count) {
        for (int i = 0; i < count; i++) {
            float ang = rng.nextFloat() * MathUtils.PI2;
            float spd = 25f + rng.nextFloat() * 55f;
            particles.add(new Particle(
                x, y,
                MathUtils.cos(ang) * spd, MathUtils.sin(ang) * spd,
                -45f,
                2.5f + rng.nextFloat() * 2.5f,
                0.28f + rng.nextFloat() * 0.22f,
                new Color(c.r, c.g, c.b, 1f)
            ));
        }
    }

    private void spawnExplosion(float x, float y) {
        for (int i = 0; i < 24; i++) {
            float ang = rng.nextFloat() * MathUtils.PI2;
            float spd = 30f + rng.nextFloat() * 95f;
            Color c = (i % 3 == 0) ? new Color(1f, 0.92f, 0.35f, 1f)
                : (i % 3 == 1) ? new Color(1f, 0.45f, 0.12f, 1f)
                : new Color(0.25f, 0.22f, 0.22f, 0.85f);
            particles.add(new Particle(
                x, y,
                MathUtils.cos(ang) * spd, MathUtils.sin(ang) * spd,
                -30f,
                4f + rng.nextFloat() * 5f,
                0.45f + rng.nextFloat() * 0.45f,
                c
            ));
        }
    }

    private float px(int y) { return y * cell; }
    private float py(int x) { return (CELLS - 1 - x) * cell; }
    private static String key(int x, int y) { return x + "," + y; }

    // ------------------------------------------------------------------ inner visual actors
    /** Styled tactical terrain with grass checker tiles, castle courtyard and border walls. */
    private final class TerrainActor extends Actor {
        TerrainActor(float size) {
            setSize(size, size);
            setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float ox = getX(), oy = getY();
            float w = getWidth(), h = getHeight();

            // Deep earthy war-map base (no chessboard look)
            batch.setColor(0.14f, 0.16f, 0.12f, parentAlpha);
            white.draw(batch, ox, oy, w, h);

            // Inner castle courtyard (weathered stone & packed earth)
            batch.setColor(0.19f, 0.18f, 0.15f, parentAlpha);
            white.draw(batch, ox + cell, oy + cell, w - 2f * cell, h - 2f * cell);

            // Dirt roads leading to the central castle keep
            float mid = (CELLS / 2) * cell;
            batch.setColor(0.24f, 0.21f, 0.16f, 0.70f * parentAlpha);
            white.draw(batch, ox + mid, oy + cell, cell, h - 2f * cell);
            white.draw(batch, ox + cell, oy + mid, w - 2f * cell, cell);

            // Fortified stone perimeter walls with battlements & corner towers
            batch.setColor(0.32f, 0.34f, 0.38f, 0.95f * parentAlpha);
            float wallT = 6f;
            white.draw(batch, ox, oy, w, wallT);
            white.draw(batch, ox, oy + h - wallT, w, wallT);
            white.draw(batch, ox, oy, wallT, h);
            white.draw(batch, ox + w - wallT, oy, wallT, h);

            // Corner bastions
            batch.setColor(0.42f, 0.44f, 0.48f, parentAlpha);
            float towerS = 14f;
            white.draw(batch, ox, oy, towerS, towerS);
            white.draw(batch, ox + w - towerS, oy, towerS, towerS);
            white.draw(batch, ox, oy + h - towerS, towerS, towerS);
            white.draw(batch, ox + w - towerS, oy + h - towerS, towerS, towerS);

            // Very faint tactical coordinate lines
            batch.setColor(1f, 1f, 1f, 0.035f * parentAlpha);
            for (int i = 1; i < CELLS; i++) {
                white.draw(batch, ox + i * cell, oy, 1f, h);
                white.draw(batch, ox, oy + i * cell, w, 1f);
            }
            batch.setColor(Color.WHITE);
        }
    }
    /** Animated squad formation rendered directly on the map with unit rows, hero aura and count badge. */
    private final class ArmyFormation extends Group {
        private final boolean isAttacker;
        private final Color teamColor;
        private final Label badge;
        private final List<EventArmyState.Unit> currentUnits = new ArrayList<>();
        private final Map<String, Integer> initialCounts = new HashMap<>();
        private boolean hasHero = false;
        private float flashAlpha = 0f;
        private float lungeX = 0f, lungeY = 0f;

        ArmyFormation(boolean isAttacker, Color teamColor) {
            this.isAttacker = isAttacker;
            this.teamColor = teamColor;
            setSize(cell, cell);
            setTouchable(Touchable.disabled);

            badge = new Label("", skin);
            badge.setFontScale(0.55f);
            badge.setColor(Color.WHITE);
            addActor(badge);
            setVisible(false);
        }

        void update(List<EventArmyState.Unit> units, boolean heroAlive) {
            currentUnits.clear();
            int total = 0;
            for (EventArmyState.Unit u : units) {
                if (u.count <= 0) continue;
                currentUnits.add(u);
                initialCounts.merge(u.type, u.count, Math::max);
                total += u.count;
            }
            this.hasHero = heroAlive;
            badge.setText(String.valueOf(total));
            badge.pack();
            badge.setPosition(cell / 2f - badge.getWidth() / 2f, -badge.getHeight() * 0.75f);
            setVisible(total > 0);
        }

        void hitFlash() {
            flashAlpha = 1f;
        }

        void lungeToward(float tx, float ty) {
            if (speed >= 50f) return;
            float dx = tx - (getX() + cell / 2f);
            float dy = ty - (getY() + cell / 2f);
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > 1f) {
                lungeX = (dx / len) * (cell * 0.28f);
                lungeY = (dy / len) * (cell * 0.28f);
            }
        }

        void reset() {
            currentUnits.clear();
            initialCounts.clear();
            hasHero = false;
            flashAlpha = 0f;
            lungeX = 0f;
            lungeY = 0f;
            clearActions();
            setVisible(false);
        }

        @Override
        public void act(float delta) {
            super.act(delta);
            float d = Math.min(delta, 0.05f) * Math.min(speed, 8f);
            if (flashAlpha > 0f) flashAlpha = Math.max(0f, flashAlpha - d * 3.5f);
            lungeX *= Math.max(0f, 1f - d * 10f);
            lungeY *= Math.max(0f, 1f - d * 10f);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            if (!isVisible()) return;
            float bx = getX() + lungeX;
            float by = getY() + lungeY;

            // Team ground ring / aura
            batch.setColor(teamColor.r, teamColor.g, teamColor.b, 0.28f * parentAlpha);
            white.draw(batch, bx - 4f, by - 4f, cell + 8f, cell + 8f);

            // Team banner pole on left/right side
            float poleX = isAttacker ? bx - 3f : bx + cell + 1f;
            batch.setColor(0.85f, 0.85f, 0.90f, parentAlpha);
            white.draw(batch, poleX, by, 2f, cell + 6f);
            batch.setColor(teamColor.r, teamColor.g, teamColor.b, parentAlpha);
            white.draw(batch, poleX + (isAttacker ? -8f : 2f), by + cell - 2f, 8f, 6f);

            // Hero golden aura & crown marker at front
            if (hasHero) {
                float pulse = 0.75f + 0.25f * MathUtils.sin(time * 6f);
                batch.setColor(1f, 0.86f, 0.20f, pulse * parentAlpha);
                white.draw(batch, bx + cell / 2f - 5f, by + cell + 1f, 10f, 6f);
            }

            // Draw individual soldiers in tactical formation rows (up to 6 soldiers per unit type)
            int row = 0;
            int rows = Math.max(1, currentUnits.size());
            float rowSpacing = Math.min(10f, (cell - 4f) / rows);
            for (EventArmyState.Unit u : currentUnits) {
                int init = Math.max(1, initialCounts.getOrDefault(u.type, u.count));
                int figures = Math.max(1, (int) Math.ceil(6.0 * u.count / init));
                Color unitCol = ArmyStatusPanel.colorOf(u.type);
                boolean isCav = u.type != null && u.type.startsWith("CAVALRY");
                boolean isArch = u.type != null && (u.type.startsWith("ARCHER") || u.type.startsWith("WALL"));

                float spacing = (cell - 4f) / Math.max(1, figures);
                float ry = by + cell - 7f - row * rowSpacing;

                for (int i = 0; i < figures; i++) {
                    float bob = hasActions() ? Math.abs(MathUtils.sin(time * 10f + i * 0.9f)) * 1.5f : 0f;
                    float sx = bx + 3f + i * spacing;
                    float sy = ry + bob;

                    // Drop shadow
                    batch.setColor(0f, 0f, 0f, 0.45f * parentAlpha);
                    white.draw(batch, sx, sy - 1.5f, isCav ? 6f : 4.5f, 2f);

                    // Soldier body (flashes white when hit)
                    float r = MathUtils.lerp(unitCol.r, 1f, flashAlpha);
                    float g = MathUtils.lerp(unitCol.g, 1f, flashAlpha);
                    float b = MathUtils.lerp(unitCol.b, 1f, flashAlpha);
                    batch.setColor(r, g, b, parentAlpha);
                    if (isCav) {
                        white.draw(batch, sx, sy, 6f, 5f); // horse + rider
                        batch.setColor(1f, 0.92f, 0.65f, parentAlpha);
                        white.draw(batch, sx + 5f, sy + 2f, 4f, 1.5f); // lance
                    } else if (isArch) {
                        white.draw(batch, sx, sy, 4f, 5.5f);
                        batch.setColor(0.85f, 0.65f, 0.35f, parentAlpha);
                        white.draw(batch, sx + 4f, sy + 1f, 1.5f, 4f); // bow
                    } else {
                        white.draw(batch, sx, sy, 4.5f, 5.5f); // infantry
                        batch.setColor(teamColor.r, teamColor.g, teamColor.b, parentAlpha);
                        white.draw(batch, sx - 1f, sy + 1f, 2f, 4f); // shield
                    }
                }
                row++;
            }

            // Dark pill behind total soldier count
            batch.setColor(0.05f, 0.06f, 0.09f, 0.85f * parentAlpha);
            white.draw(batch, bx + badge.getX() - 3f, by + badge.getY() - 1f, badge.getWidth() + 6f, badge.getHeight() + 2f);

            batch.setColor(Color.WHITE);
            super.draw(batch, parentAlpha);
        }
    }

    /** Renders arcing arrows, tower bolts, sword slashes and smoke/fire particles in one fast pass. */
    private final class EffectsActor extends Actor {
        EffectsActor(float size) {
            setSize(size, size);
            setTouchable(Touchable.disabled);
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            // 1. Smoke, fire & spark particles
            for (Particle pt : particles) {
                float a = MathUtils.clamp(1f - pt.age / pt.life, 0f, 1f);
                batch.setColor(pt.color.r, pt.color.g, pt.color.b, pt.color.a * a * parentAlpha);
                white.draw(batch, pt.x - pt.size / 2f, pt.y - pt.size / 2f, pt.size, pt.size);
            }

            // 2. Arcing projectiles (arrows & tower firebolts)
            for (Projectile pr : projectiles) {
                float t = MathUtils.clamp(pr.t, 0f, 1f);
                float x = MathUtils.lerp(pr.sx, pr.tx, t);
                float y = MathUtils.lerp(pr.sy, pr.ty, t) + 4f * pr.arc * t * (1f - t);

                // Compute flight trail tail slightly behind t
                float pt = Math.max(0f, t - 0.14f);
                float px0 = MathUtils.lerp(pr.sx, pr.tx, pt);
                float py0 = MathUtils.lerp(pr.sy, pr.ty, pt) + 4f * pr.arc * pt * (1f - pt);

                // Draw arrow/bolt shaft as thin segmented steps
                batch.setColor(pr.color.r, pr.color.g, pr.color.b, parentAlpha);
                float thick = pr.heavy ? 3.5f : 2.0f;
                int segs = 4;
                for (int s = 0; s <= segs; s++) {
                    float f = s / (float) segs;
                    float sx = MathUtils.lerp(px0, x, f);
                    float sy = MathUtils.lerp(py0, y, f);
                    white.draw(batch, sx - thick / 2f, sy - thick / 2f, thick, thick);
                }
                // Bright tip
                batch.setColor(1f, 1f, 1f, parentAlpha);
                white.draw(batch, x - thick * 0.6f, y - thick * 0.6f, thick * 1.2f, thick * 1.2f);
            }

            // 3. Melee sword slashes
            for (SlashFx sl : slashes) {
                float a = MathUtils.clamp(1f - sl.age / sl.life, 0f, 1f);
                float rad = sl.angleDeg * MathUtils.degreesToRadians;
                float dx = MathUtils.cos(rad) * sl.length * 0.5f;
                float dy = MathUtils.sin(rad) * sl.length * 0.5f;
                batch.setColor(sl.color.r, sl.color.g, sl.color.b, a * parentAlpha);
                int steps = 7;
                for (int i = 0; i <= steps; i++) {
                    float f = i / (float) steps;
                    float sx = MathUtils.lerp(sl.x - dx, sl.x + dx, f);
                    float sy = MathUtils.lerp(sl.y - dy, sl.y + dy, f);
                    float w = (1f - Math.abs(f - 0.5f) * 1.6f) * 4.5f;
                    white.draw(batch, sx - w / 2f, sy - w / 2f, w, w);
                }
            }

            batch.setColor(Color.WHITE);
        }
    }

    private static final class Projectile {
        final float sx, sy, tx, ty, arc, duration;
        final Color color;
        final boolean heavy;
        float t = 0f;

        Projectile(float sx, float sy, float tx, float ty, float arc, float duration, Color color, boolean heavy) {
            this.sx = sx;
            this.sy = sy;
            this.tx = tx;
            this.ty = ty;
            this.arc = arc;
            this.duration = Math.max(0.08f, duration);
            this.color = color;
            this.heavy = heavy;
        }
    }

    private static final class Particle {
        float x, y, vx, vy;
        final float gravity, size, life;
        final Color color;
        float age = 0f;

        Particle(float x, float y, float vx, float vy, float gravity, float size, float life, Color color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.gravity = gravity;
            this.size = size;
            this.life = Math.max(0.05f, life);
            this.color = color;
        }
    }

    private static final class SlashFx {
        final float x, y, angleDeg, length, life;
        final Color color;
        float age = 0f;

        SlashFx(float x, float y, float angleDeg, float length, Color color, float life) {
            this.x = x;
            this.y = y;
            this.angleDeg = angleDeg;
            this.length = length;
            this.color = color;
            this.life = life;
        }
    }
}
