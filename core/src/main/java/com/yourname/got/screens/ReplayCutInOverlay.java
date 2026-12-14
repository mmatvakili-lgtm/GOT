package com.yourname.got.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Scaling;

import java.util.HashMap;
import java.util.Map;

/**
 * Full-screen widescreen cinematic cut-in for major moments in battle replays
 * (opening clash and hero duels) with letterbox bars, gilded hero portraits, and smooth scale motion.
 */
public final class ReplayCutInOverlay {
    private static final Map<String, Drawable> ART_CACHE = new HashMap<>();

    private final Skin skin;
    private final Stage stage;
    private Table activeOverlay;

    public ReplayCutInOverlay(Skin skin, Stage stage) {
        this.skin = skin;
        this.stage = stage;
    }

    public boolean isShowing() {
        return activeOverlay != null && activeOverlay.getStage() != null;
    }

    public void dismiss() {
        if (activeOverlay != null) {
            activeOverlay.clearActions();
            activeOverlay.remove();
            activeOverlay = null;
        }
    }

    public void showOpeningClash(String attackerName, String defenderName) {
        showCinema(
            "images/cinematic/battle_clash.jpg",
            "THE SIEGE BEGINS",
            attackerName.toUpperCase() + "   VS   " + defenderName.toUpperCase(),
            null, null,
            new Color(1.0f, 0.78f, 0.24f, 1f),
            2.4f
        );
    }

    public void showHeroDuel(String atkHero, String defHero, boolean attackerWon) {
        String winner = attackerWon ? atkHero : defHero;
        showCinema(
            "images/cinematic/hero_duel.jpg",
            "CHAMPIONS CLASH",
            atkHero + "  vs  " + defHero + "   —   VICTOR: " + winner.toUpperCase(),
            HeroArt.forHeroName(atkHero),
            HeroArt.forHeroName(defHero),
            new Color(1.0f, 0.52f, 0.18f, 1f),
            3.0f
        );
    }

    private void showCinema(String artPath, String headline, String subtext,
                            Drawable leftPortrait, Drawable rightPortrait,
                            Color accent, float holdSeconds) {
        dismiss();

        float sw = stage.getWidth();
        float sh = stage.getHeight();
        float barH = Math.max(70f, sh * 0.12f);

        Table root = new Table();
        root.setFillParent(true);
        root.setBackground(skin.newDrawable("white", new Color(0.01f, 0.01f, 0.03f, 0.94f)));

        // Top letterbox bar
        Table topBar = new Table(skin);
        topBar.setBackground(skin.newDrawable("white", Color.BLACK));
        Label headLbl = new Label(headline, skin);
        headLbl.setFontScale(1.85f);
        headLbl.setColor(accent);
        headLbl.setAlignment(Align.center);
        topBar.add(headLbl).expand().center();

        // Center widescreen visual stack
        Stack center = new Stack();
        Drawable art = loadArt(artPath);
        if (art != null) {
            Image bgImg = new Image(art);
            bgImg.setScaling(Scaling.fill);
            bgImg.setOrigin(Align.center);
            bgImg.addAction(Actions.scaleTo(1.07f, 1.07f, holdSeconds + 0.6f, Interpolation.sineOut));
            center.add(bgImg);
        }

        // Subtle vignette & portrait layer for hero duels
        Table portraitLayer = new Table();
        portraitLayer.setFillParent(true);
        portraitLayer.pad(24f, 48f, 24f, 48f);
        if (leftPortrait != null) {
            portraitLayer.add(framedPortrait(leftPortrait, new Color(1f, 0.55f, 0.18f, 1f))).left();
        }
        portraitLayer.add().expandX();
        if (rightPortrait != null) {
            portraitLayer.add(framedPortrait(rightPortrait, new Color(0.28f, 0.80f, 1f, 1f))).right();
        }
        center.add(portraitLayer);

        // Bottom letterbox bar
        Table bottomBar = new Table(skin);
        bottomBar.setBackground(skin.newDrawable("white", Color.BLACK));
        Label subLbl = new Label(subtext, skin);
        subLbl.setFontScale(1.15f);
        subLbl.setColor(Color.WHITE);
        subLbl.setAlignment(Align.center);
        Label hint = new Label("Click anywhere to return to the battlefield", skin);
        hint.setFontScale(0.72f);
        hint.setColor(Color.LIGHT_GRAY);
        bottomBar.add(subLbl).padTop(8f).row();
        bottomBar.add(hint).padTop(4f).padBottom(6f);

        root.add(topBar).growX().height(barH).row();
        root.add(new Image(skin.newDrawable("white", accent))).growX().height(3f).row();
        root.add(center).width(sw).height(sh - barH * 2f - 6f).row();
        root.add(new Image(skin.newDrawable("white", accent))).growX().height(3f).row();
        root.add(bottomBar).growX().height(barH);

        root.addListener(new ClickListener() {
            @Override public void clicked(InputEvent event, float x, float y) { dismiss(); }
        });

        root.getColor().a = 0f;
        root.addAction(Actions.sequence(
            Actions.fadeIn(0.28f),
            Actions.delay(holdSeconds),
            Actions.fadeOut(0.32f),
            Actions.run(this::dismiss)
        ));

        activeOverlay = root;
        stage.addActor(root);
        root.toFront();
    }

    private Table framedPortrait(Drawable portrait, Color border) {
        Table frame = new Table(skin);
        frame.setBackground(skin.newDrawable("white", border));
        frame.pad(4f);
        Image img = new Image(portrait);
        img.setScaling(Scaling.fit);
        frame.add(img).size(190f);
        return frame;
    }

    private static Drawable loadArt(String path) {
        if (ART_CACHE.containsKey(path)) return ART_CACHE.get(path);
        try {
            if (!Gdx.files.internal(path).exists()) {
                ART_CACHE.put(path, null);
                return null;
            }
            Texture t = new Texture(Gdx.files.internal(path));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            Drawable d = new TextureRegionDrawable(new TextureRegion(t));
            ART_CACHE.put(path, d);
            return d;
        } catch (RuntimeException e) {
            ART_CACHE.put(path, null);
            return null;
        }
    }
}
