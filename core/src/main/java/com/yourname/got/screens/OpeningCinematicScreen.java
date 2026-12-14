package com.yourname.got.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.yourname.got.GoTGame;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.system.EndingScript;
import com.yourname.got.logic.system.OpeningScript;

import java.util.List;
import java.util.Random;

/**
 * Full-screen opening prologue played once when entering a campaign.
 * Powered by CinematicMediaPlayer with Pause/Play, Prev/Next, Voice toggle,
 * gilded house hero portrait, and instant Enter Realm skip.
 */
public class OpeningCinematicScreen implements Screen {
    private static final float FADE = 0.70f;
    private static final int PARTICLES = 200;

    private final GoTGame game;
    private final Runnable onFinish;
    private final String kingdom;
    private final List<OpeningScript.Scene> scenes;

    private final Stage stage = new Stage(new ScreenViewport());
    private final Skin skin = UiTheme.loadSkin();
    private final SpriteBatch batch = new SpriteBatch();
    private final CinematicMediaPlayer media = new CinematicMediaPlayer();
    private final Texture pixel;
    private final Drawable heroPortrait;

    private int index = 0;
    private float sceneTime = 0f;
    private float totalTime = 0f;
    private boolean paused = false;
    private boolean finished = false;

    private final Label titleShadow, titleLbl, subLbl, capShadow, capLbl, counterLbl;
    private final TextButton btnPrev, btnPause, btnNext, btnVoice, btnEnter;

    private final float[] px = new float[PARTICLES];
    private final float[] py = new float[PARTICLES];
    private final float[] pv = new float[PARTICLES];
    private final float[] ps = new float[PARTICLES];
    private final float[] pp = new float[PARTICLES];
    private final Random rng = new Random(31);

    public OpeningCinematicScreen(GoTGame game, GameUser user, GameOfThrones gameData, Runnable onFinish) {
        this.game = game;
        this.onFinish = onFinish;

        String k = null;
        try {
            if (user != null && user.getKingdom() != null && user.getKingdom().getType() != null) {
                k = user.getKingdom().getType().name();
            }
        } catch (RuntimeException ignored) {}
        this.kingdom = k;
        this.heroPortrait = HeroArt.forKingdom(kingdom);

        String player = user == null ? "" : user.getUsername();
        String gName = gameData == null ? "" : gameData.getName();
        this.scenes = OpeningScript.build(kingdom, player, gName);

        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        titleShadow = new Label("", skin); titleShadow.setAlignment(Align.center);
        titleLbl = new Label("", skin); titleLbl.setAlignment(Align.center);
        subLbl = new Label("", skin); subLbl.setAlignment(Align.center);
        capShadow = new Label("", skin); capShadow.setWrap(true); capShadow.setAlignment(Align.top, Align.center);
        capLbl = new Label("", skin); capLbl.setWrap(true); capLbl.setAlignment(Align.top, Align.center);
        counterLbl = new Label("", skin); counterLbl.setFontScale(0.76f);
        counterLbl.setColor(0.84f, 0.87f, 0.92f, 0.95f);

        btnPrev = makeBtn("< Prev", this::prevScene, false);
        btnPause = makeBtn("Pause", this::togglePause, false);
        btnNext = makeBtn("Next >", this::nextScene, false);
        btnVoice = makeBtn("Voice: On", this::toggleVoice, false);
        btnEnter = makeBtn("Enter Realm >>", this::finishPrologue, true);

        stage.addActor(titleShadow);
        stage.addActor(titleLbl);
        stage.addActor(subLbl);
        stage.addActor(capShadow);
        stage.addActor(capLbl);
        stage.addActor(counterLbl);
        stage.addActor(btnPrev);
        stage.addActor(btnPause);
        stage.addActor(btnNext);
        stage.addActor(btnVoice);
        stage.addActor(btnEnter);

        for (int i = 0; i < PARTICLES; i++) respawn(i, true);
        loadCurrentSceneMedia();
    }

    private TextButton makeBtn(String label, final Runnable action, boolean primary) {
        TextButton b = (primary && skin.has("primary", TextButton.TextButtonStyle.class))
            ? new TextButton(label, skin, "primary") : new TextButton(label, skin);
        b.getLabel().setFontScale(0.80f);
        b.pad(0f, 10f, 0f, 10f);
        b.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { action.run(); }
        });
        return b;
    }

    private OpeningScript.Scene current() {
        return scenes.get(Math.min(index, scenes.size() - 1));
    }

    private void loadCurrentSceneMedia() {
        OpeningScript.Scene sc = current();
        media.loadScene(sc.mediaKey, "dawn_rise", sc.voiceKey, game == null ? null : game.getMusicManager());
    }

    private void respawn(int i, boolean anywhere) {
        float w = Math.max(1f, Gdx.graphics.getWidth());
        float h = Math.max(1f, Gdx.graphics.getHeight());
        px[i] = rng.nextFloat() * w;
        py[i] = anywhere ? rng.nextFloat() * h : h + 10f;
        pv[i] = 0.4f + rng.nextFloat();
        ps[i] = 1.6f + rng.nextFloat() * 3.2f;
        pp[i] = rng.nextFloat() * 6.28f;
    }

    private void togglePause() {
        paused = !paused;
        btnPause.setText(paused ? "Play" : "Pause");
        media.setPaused(paused, game == null ? null : game.getMusicManager());
    }

    private void toggleVoice() {
        boolean next = !media.isVoiceEnabled();
        media.setVoiceEnabled(next, game == null ? null : game.getMusicManager());
        btnVoice.setText(next ? "Voice: On" : "Voice: Off");
    }

    private void prevScene() {
        index = Math.max(0, index - 1);
        sceneTime = 0f;
        paused = false;
        btnPause.setText("Pause");
        media.setPaused(false, game == null ? null : game.getMusicManager());
        loadCurrentSceneMedia();
    }

    private void nextScene() {
        if (index + 1 >= scenes.size()) {
            finishPrologue();
            return;
        }
        index++;
        sceneTime = 0f;
        paused = false;
        btnPause.setText("Pause");
        media.setPaused(false, game == null ? null : game.getMusicManager());
        loadCurrentSceneMedia();
    }

    private void finishPrologue() {
        if (finished) return;
        finished = true;
        media.stopVoice(game == null ? null : game.getMusicManager());
        if (onFinish != null) onFinish.run();
    }

    @Override
    public void render(float delta) {
        delta = Math.min(delta, 0.05f);
        float step = paused ? 0f : delta;
        sceneTime += step;
        totalTime += step;
        media.update(step);

        if (!paused && sceneTime >= current().seconds && !media.isVoicePlaying()) {
            nextScene();
            if (finished) return;
        }

        Gdx.gl.glClearColor(0.01f, 0.01f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        OpeningScript.Scene sc = current();
        float w = stage.getWidth();
        float h = stage.getHeight();
        float p = MathUtils.clamp(sceneTime / sc.seconds, 0f, 1f);
        float fadeIn = MathUtils.clamp(sceneTime / FADE, 0f, 1f);
        float fadeOut = media.isVoicePlaying() ? 1f : MathUtils.clamp((sc.seconds - sceneTime) / FADE, 0f, 1f);
        float fade = paused ? 1f : Math.min(fadeIn, fadeOut);

        batch.setProjectionMatrix(stage.getCamera().combined);
        batch.begin();
        batch.setColor(0.02f, 0.02f, 0.04f, 1f);
        batch.draw(pixel, 0, 0, w, h);

        Texture frame = media.getCurrentTexture();
        if (frame != null) {
            float zoom = media.isPlayingAnimatedClip() ? 1.02f : (1.05f + 0.10f * p);
            float scale = Math.max(w / (float) frame.getWidth(), h / (float) frame.getHeight()) * zoom;
            float bw = frame.getWidth() * scale;
            float bh = frame.getHeight() * scale;
            float driftX = media.isPlayingAnimatedClip() ? 0f : (p - 0.5f) * 0.045f * w * ((index % 2 == 0) ? 1f : -1f);
            batch.setColor(0.92f * fade, 0.92f * fade, 0.96f * fade, 1f);
            batch.draw(frame, (w - bw) / 2f + driftX, (h - bh) / 2f, bw, bh);
        }

        // Gilded hero portrait card on the House introduction scene
        if (sc.showHeroPortrait && heroPortrait != null) {
            float sz = Math.min(230f, h * 0.27f);
            float hx = (w - sz) / 2f;
            float hy = h * 0.48f;
            batch.setColor(UiTheme.GOLD.r, UiTheme.GOLD.g, UiTheme.GOLD.b, 0.92f * fade);
            batch.draw(pixel, hx - 4f, hy - 4f, sz + 8f, sz + 8f);
            batch.setColor(0.05f, 0.05f, 0.08f, 0.95f * fade);
            batch.draw(pixel, hx - 2f, hy - 2f, sz + 4f, sz + 4f);
            batch.setColor(1f, 1f, 1f, fade);
            heroPortrait.draw(batch, hx, hy, sz, sz);
        }

        // Ambient weather particles matching scene mood
        boolean snow = sc.mood == EndingScript.Mood.NIGHT || sc.mood == EndingScript.Mood.STORM;
        boolean embers = sc.mood == EndingScript.Mood.FIRE;
        for (int i = 0; i < PARTICLES; i++) {
            if (!paused && step > 0f) {
                float sway = MathUtils.sin(totalTime * 1.1f + pp[i]) * 24f;
                if (snow) {
                    py[i] -= (60f + 120f * pv[i]) * step;
                    px[i] += (45f + sway) * step;
                } else if (embers) {
                    py[i] += (55f + 115f * pv[i]) * step;
                    px[i] += sway * step;
                } else {
                    py[i] += (15f + 26f * pv[i]) * step;
                    px[i] += sway * 0.4f * step;
                }
                if (py[i] < -12f || py[i] > h + 12f || px[i] < -12f || px[i] > w + 12f) {
                    respawn(i, false);
                    py[i] = snow ? h + 10f : -10f;
                }
            }
            if (snow) batch.setColor(0.92f, 0.97f, 1f, 0.72f * fade);
            else if (embers) batch.setColor(1f, 0.55f + 0.3f * pv[i], 0.14f, 0.85f * fade);
            else batch.setColor(1f, 0.90f, 0.55f, 0.52f * fade);
            batch.draw(pixel, px[i], py[i], ps[i], ps[i]);
        }

        // Cinema bars & subtitle backdrop
        float bar = Math.max(54f, h * 0.10f);
        batch.setColor(0f, 0f, 0f, 0.64f * fade);
        batch.draw(pixel, 0, bar, w, h * 0.29f);
        batch.setColor(0f, 0f, 0f, 1f);
        batch.draw(pixel, 0, 0, w, bar);
        batch.draw(pixel, 0, h - bar, w, bar);
        batch.setColor(UiTheme.GOLD.r, UiTheme.GOLD.g, UiTheme.GOLD.b, 0.85f * fade);
        batch.draw(pixel, 0, bar, w * p, 3f);
        batch.draw(pixel, 0, h - bar - 1.5f, w, 1.5f);
        batch.setColor(Color.WHITE);
        batch.end();

        // Typography
        titleLbl.setText(sc.title);
        titleLbl.setColor(UiTheme.GOLD.r, UiTheme.GOLD.g, UiTheme.GOLD.b, fade);
        titleLbl.setFontScale(1.55f);
        titleLbl.pack();
        titleShadow.setText(sc.title);
        titleShadow.setColor(0f, 0f, 0f, 0.90f * fade);
        titleShadow.setFontScale(1.55f);
        titleShadow.pack();
        float tx = (w - titleLbl.getWidth()) / 2f;
        float ty = bar + h * 0.21f;
        titleLbl.setPosition(tx, ty);
        titleShadow.setPosition(tx + 2.5f, ty - 2.5f);

        subLbl.setText(sc.subtitle);
        subLbl.setColor(0.80f, 0.86f, 0.95f, fade);
        subLbl.setFontScale(0.82f);
        subLbl.pack();
        subLbl.setPosition((w - subLbl.getWidth()) / 2f, bar + h * 0.165f);

        int chars = paused ? sc.text.length() : (int) Math.min(sc.text.length(), sceneTime * 44f);
        String visible = sc.text.substring(0, chars);
        float capW = Math.min(w * 0.76f, 960f);
        float capX = (w - capW) / 2f;
        float capY = bar + h * 0.02f;
        float capH = h * 0.135f;
        capLbl.setText(visible);
        capLbl.setColor(0.97f, 0.97f, 0.99f, fade);
        capLbl.setFontScale(1.06f);
        capLbl.setBounds(capX, capY, capW, capH);
        capShadow.setText(visible);
        capShadow.setColor(0f, 0f, 0f, 0.90f * fade);
        capShadow.setFontScale(1.06f);
        capShadow.setBounds(capX + 2f, capY - 2f, capW, capH);

        counterLbl.setText("Prologue " + (index + 1) + "/" + scenes.size() + (paused ? "  [PAUSED]" : ""));
        counterLbl.pack();
        counterLbl.setPosition(18f, (bar - counterLbl.getHeight()) / 2f);

        float btnH = Math.min(38f, bar - 12f);
        float btnY = (bar - btnH) / 2f;
        btnEnter.setSize(162f, btnH);
        btnEnter.setPosition(w - btnEnter.getWidth() - 16f, btnY);
        btnVoice.setSize(120f, btnH);
        btnVoice.setPosition(btnEnter.getX() - btnVoice.getWidth() - 8f, btnY);
        btnNext.setSize(96f, btnH);
        btnNext.setPosition(btnVoice.getX() - btnNext.getWidth() - 8f, btnY);
        btnPause.setSize(96f, btnH);
        btnPause.setPosition(btnNext.getX() - btnPause.getWidth() - 8f, btnY);
        btnPrev.setSize(96f, btnH);
        btnPrev.setPosition(btnPause.getX() - btnPrev.getWidth() - 8f, btnY);

        stage.act(delta);
        stage.draw();
    }

    @Override
    public void show() {
        InputMultiplexer mux = new InputMultiplexer(stage, new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (keycode == Input.Keys.ESCAPE) { finishPrologue(); return true; }
                if (keycode == Input.Keys.SPACE || keycode == Input.Keys.P) { togglePause(); return true; }
                if (keycode == Input.Keys.LEFT) { prevScene(); return true; }
                if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.ENTER) { nextScene(); return true; }
                return false;
            }
        });
        Gdx.input.setInputProcessor(mux);
    }

    @Override public void resize(int width, int height) { stage.getViewport().update(width, height, true); }
    @Override public void pause() {}
    @Override public void resume() {}

    @Override
    public void hide() {
        media.stopVoice(game == null ? null : game.getMusicManager());
        if (Gdx.input.getInputProcessor() != null) Gdx.input.setInputProcessor(null);
    }

    @Override
    public void dispose() {
        media.dispose(game == null ? null : game.getMusicManager());
        stage.dispose();
        skin.dispose();
        batch.dispose();
        pixel.dispose();
    }
}
