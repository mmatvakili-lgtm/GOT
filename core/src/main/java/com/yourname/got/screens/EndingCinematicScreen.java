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
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.yourname.got.GoTGame;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.login.PlayerResult;
import com.yourname.got.logic.model.GameRecord;
import com.yourname.got.logic.system.EndingScript;
import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.util.UserSettings;
import com.yourname.got.mediator.GameMediator;

import java.util.List;
import java.util.Random;

/**
 * Full-screen directed ending film powered by CinematicMediaPlayer:
 * plays animated frame-sequence clips or pure cinematic artwork (never the HUD map backgrounds),
 * synchronized English voiceover, weather, lightning, camera motion, Pause/Resume & Prev/Next controls.
 */
public class EndingCinematicScreen implements Screen {
    private static final float FADE = 0.75f;
    private static final int PARTICLES = 240;

    private final GoTGame game;
    private final GameMediator mediator;
    private final GameRecord record;
    private final Stage stage = new Stage(new ScreenViewport());
    private final Skin skin = UiTheme.loadSkin();
    private final SpriteBatch batch = new SpriteBatch();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final CinematicMediaPlayer media = new CinematicMediaPlayer();
    private final Texture pixel;

    private final EndingScript.Kind kind;
    private final String kingdom;
    private final String playerName;
    private final List<EndingScript.Shot> shots;

    private int shotIndex = 0;
    private float shotTime = 0f;
    private float totalTime = 0f;
    private boolean paused = false;
    private boolean standingsShown = false;
    private boolean failed = false;
    private Table standingsRoot;

    private final Label titleShadow, title;
    private final Label captionShadow, caption;
    private final Label shotCounter;
    private final TextButton btnPrev, btnPause, btnNext, btnVoice, btnSkip;

    private final float[] px = new float[PARTICLES];
    private final float[] py = new float[PARTICLES];
    private final float[] pv = new float[PARTICLES];
    private final float[] ps = new float[PARTICLES];
    private final float[] pp = new float[PARTICLES];

    private final Random rng = new Random(19);
    private float flash = 0f;
    private float nextFlash = 2.2f;
    private float boltX = 0.5f;
    private float shakeTime = 0f;
    private float shakePower = 0f;

    public EndingCinematicScreen(GoTGame game, GameMediator mediator, GameRecord record, GameUser user) {
        this.game = game;
        this.mediator = mediator;
        this.record = record;
        this.playerName = user == null ? "" : user.getUsername();
        String k = null;
        try {
            if (user != null && user.getKingdom() != null) k = user.getKingdom().getType().name();
        } catch (RuntimeException ignored) {}
        this.kingdom = k;

        PlayerResult mine = null;
        int survivors = 0, players = 0;
        for (PlayerResult r : record.getPlayerResults()) {
            players++;
            if (r.getStatus() != PlayerResult.PlayerStatus.DEFEATED) survivors++;
            if (r.getUsername().equals(playerName)) mine = r;
        }
        this.kind = EndingScript.kindFor(record.getFinalGameResult(), mine == null ? null : mine.getStatus());
        this.shots = EndingScript.build(kind, kingdom, playerName, mine == null ? players : mine.getFinalRank(), survivors, players);

        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        pixel = new Texture(pm);
        pm.dispose();

        titleShadow = new Label("", skin);
        titleShadow.setAlignment(Align.center);
        title = new Label("", skin);
        title.setAlignment(Align.center);

        captionShadow = new Label("", skin);
        captionShadow.setWrap(true);
        captionShadow.setAlignment(Align.top, Align.center);
        caption = new Label("", skin);
        caption.setWrap(true);
        caption.setAlignment(Align.top, Align.center);

        shotCounter = new Label("", skin);
        shotCounter.setFontScale(0.76f);
        shotCounter.setColor(0.84f, 0.87f, 0.92f, 0.95f);

        btnPrev = makeControlBtn("< Prev", this::prevShot);
        btnPause = makeControlBtn("Pause", this::togglePause);
        btnNext = makeControlBtn("Next >", this::nextShot);
        btnVoice = makeControlBtn("Voice: On", this::toggleVoice);
        btnSkip = makeControlBtn("Skip >>", this::showStandings);

        addFilmActors();
        for (int i = 0; i < PARTICLES; i++) respawn(i, true);

        try {
            boolean good = kind == EndingScript.Kind.DAWN || kind == EndingScript.Kind.THRONE;
            if (game != null && game.getMusicManager() != null) {
                game.getMusicManager().setVolume(UserSettings.getMusicVolume());
                game.getMusicManager().playMusic(good ? "music_victory" : "music_game_over");
            }
        } catch (RuntimeException e) {
            GameLog.error("Ending music could not start: " + e);
        }

        loadCurrentShotMedia();
    }

    private TextButton makeControlBtn(String text, final Runnable action) {
        TextButton b = new TextButton(text, skin);
        b.getLabel().setFontScale(0.80f);
        b.pad(0f, 10f, 0f, 10f);
        b.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { action.run(); }
        });
        return b;
    }

    private void addFilmActors() {
        stage.addActor(titleShadow);
        stage.addActor(title);
        stage.addActor(captionShadow);
        stage.addActor(caption);
        stage.addActor(shotCounter);
        stage.addActor(btnPrev);
        stage.addActor(btnPause);
        stage.addActor(btnNext);
        stage.addActor(btnVoice);
        stage.addActor(btnSkip);
        paused = false;
        btnPause.setText("Pause");
    }

    private EndingScript.Shot shot() {
        return shots.get(Math.min(shotIndex, shots.size() - 1));
    }

    private void loadCurrentShotMedia() {
        EndingScript.Shot s = shot();
        String fallback = (s.mood == EndingScript.Mood.NIGHT || s.mood == EndingScript.Mood.STORM)
            ? "army_of_dead" : (s.mood == EndingScript.Mood.FIRE ? "kingdom_siege" : "dawn_rise");
        media.loadScene(s.mediaKey, fallback, s.voiceKey, game == null ? null : game.getMusicManager());
    }

    private void respawn(int i, boolean anywhere) {
        float w = Math.max(1f, stage.getWidth());
        float h = Math.max(1f, stage.getHeight());
        px[i] = rng.nextFloat() * w;
        py[i] = anywhere ? rng.nextFloat() * h : h + 10f;
        pv[i] = 0.4f + rng.nextFloat();
        ps[i] = 1.8f + rng.nextFloat() * 3.6f;
        pp[i] = rng.nextFloat() * 6.28f;
    }

    private void togglePause() {
        if (standingsShown) return;
        paused = !paused;
        btnPause.setText(paused ? "Play" : "Pause");
        media.setPaused(paused, game == null ? null : game.getMusicManager());
    }

    private void toggleVoice() {
        if (standingsShown) return;
        boolean next = !media.isVoiceEnabled();
        media.setVoiceEnabled(next, game == null ? null : game.getMusicManager());
        btnVoice.setText(next ? "Voice: On" : "Voice: Off");
    }

    private void prevShot() {
        if (standingsShown) return;
        shotIndex = Math.max(0, shotIndex - 1);
        shotTime = 0f;
        paused = false;
        btnPause.setText("Pause");
        media.setPaused(false, game == null ? null : game.getMusicManager());
        loadCurrentShotMedia();
    }

    private void nextShot() {
        if (standingsShown) return;
        if (shotIndex + 1 >= shots.size()) {
            showStandings();
            return;
        }
        shotIndex++;
        shotTime = 0f;
        paused = false;
        btnPause.setText("Pause");
        media.setPaused(false, game == null ? null : game.getMusicManager());
        loadCurrentShotMedia();
        if ("night_king_falls".equals(shot().mediaKey) || "hero_duel".equals(shot().mediaKey)) {
            shakeTime = 0.75f;
            shakePower = 11f;
            flash = 0.55f;
            boltX = 0.35f + rng.nextFloat() * 0.3f;
        }
    }

    @Override
    public void render(float delta) {
        delta = Math.min(delta, 0.05f);
        Gdx.gl.glClearColor(0.01f, 0.01f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        try {
            if (!standingsShown && !failed) {
                float stepDelta = paused ? 0f : delta;
                shotTime += stepDelta;
                totalTime += stepDelta;
                media.update(stepDelta);
                if (!paused && shotTime >= shot().seconds && !media.isVoicePlaying()) {
                    nextShot();
                }
                if (!standingsShown) {
                    drawFilm(stepDelta);
                }
            }
        } catch (RuntimeException e) {
            GameLog.error("The ending film failed, showing the standings instead: " + e);
            failed = true;
            showStandings();
        }
        stage.act(delta);
        stage.draw();
    }

    private void drawFilm(float delta) {
        EndingScript.Shot s = shot();
        float w = stage.getWidth();
        float h = stage.getHeight();
        float p = MathUtils.clamp(shotTime / s.seconds, 0f, 1f);
        float fadeIn = MathUtils.clamp(shotTime / FADE, 0f, 1f);
        float fadeOut = media.isVoicePlaying() ? 1f : MathUtils.clamp((s.seconds - shotTime) / FADE, 0f, 1f);
        float fade = paused ? 1f : Math.min(fadeIn, fadeOut);

        float shakeX = 0f, shakeY = 0f;
        if (shakeTime > 0f) {
            if (!paused) shakeTime = Math.max(0f, shakeTime - delta);
            float mag = shakePower * (shakeTime + 0.15f);
            shakeX = (rng.nextFloat() * 2f - 1f) * mag;
            shakeY = (rng.nextFloat() * 2f - 1f) * mag;
        }

        batch.setProjectionMatrix(stage.getCamera().combined);
        shapes.setProjectionMatrix(stage.getCamera().combined);

        Texture frame = media.getCurrentTexture();
        float[] tint = tintFor(s.mood);

        batch.begin();
        // Solid black base
        batch.setColor(0.02f, 0.02f, 0.04f, 1f);
        batch.draw(pixel, 0, 0, w, h);

        if (frame != null) {
            // Animated clips use gentle framing; still paintings use full Ken Burns zoom + pan
            float zoom = media.isPlayingAnimatedClip() ? 1.02f : (1.05f + 0.11f * p);
            float scale = Math.max(w / (float) frame.getWidth(), h / (float) frame.getHeight()) * zoom;
            float bw = frame.getWidth() * scale;
            float bh = frame.getHeight() * scale;
            float dir = (shotIndex % 2 == 0) ? 1f : -1f;
            float driftX = media.isPlayingAnimatedClip() ? 0f : (p - 0.5f) * 0.045f * w * dir;
            float driftY = media.isPlayingAnimatedClip() ? 0f : (p - 0.5f) * 0.02f * h;
            batch.setColor(tint[0] * fade, tint[1] * fade, tint[2] * fade, 1f);
            batch.draw(frame, (w - bw) / 2f + driftX + shakeX, (h - bh) / 2f + driftY + shakeY, bw, bh);
        } else {
            batch.setColor(tint[0] * 0.35f * fade, tint[1] * 0.35f * fade, tint[2] * 0.35f * fade, 1f);
            batch.draw(pixel, 0, 0, w, h);
        }

        drawWeather(s.mood, delta, w, h, fade);

        if (!paused && (s.mood == EndingScript.Mood.STORM || s.mood == EndingScript.Mood.NIGHT)) {
            nextFlash -= delta;
            if (nextFlash <= 0f) {
                flash = 0.55f;
                boltX = 0.15f + rng.nextFloat() * 0.7f;
                shakeTime = 0.25f;
                shakePower = 5f;
                nextFlash = 2.6f + rng.nextFloat() * 3.5f;
            }
        }
        if (flash > 0f) {
            batch.setColor(0.75f, 0.90f, 1f, flash * 0.40f * fade);
            batch.draw(pixel, 0, 0, w, h);
            if (!paused) flash = Math.max(0f, flash - delta * 2.2f);
        }

        // Cinema bars & readable subtitle gradient box
        float bar = Math.max(54f, h * 0.10f);
        batch.setColor(0f, 0f, 0f, 0.62f * fade);
        batch.draw(pixel, 0, bar, w, h * 0.26f);
        batch.setColor(0f, 0f, 0f, 1f);
        batch.draw(pixel, 0, 0, w, bar);
        batch.draw(pixel, 0, h - bar, w, bar);

        // Progress line
        Color trim = titleColor(s.mood, 0.85f * fade);
        batch.setColor(trim);
        batch.draw(pixel, 0, bar, w * p, 3f);
        batch.draw(pixel, 0, h - bar - 1.5f, w, 1.5f);
        batch.setColor(Color.WHITE);
        batch.end();

        // Forked lightning overlay during storm flashes
        if (flash > 0.22f) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            drawLightningBolt(w * boltX, h - bar, bar + h * 0.25f, flash * fade);
            shapes.end();
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }

        // Crisp shadowed title & subtitle (full text shown immediately if paused)
        int chars = paused ? s.text.length() : (int) Math.min(s.text.length(), shotTime * 44f);
        String visibleTitle = (paused || shotTime > 0.2f) ? s.title : "";
        String visibleCaption = s.text.substring(0, chars);
        float titleAlpha = paused ? 1f : MathUtils.clamp((shotTime - 0.2f) / 0.6f, 0f, 1f) * fade;

        title.setText(visibleTitle);
        title.setColor(titleColor(s.mood, titleAlpha));
        title.setFontScale(1.60f);
        title.pack();

        titleShadow.setText(visibleTitle);
        titleShadow.setColor(0f, 0f, 0f, 0.90f * titleAlpha);
        titleShadow.setFontScale(1.60f);
        titleShadow.pack();

        float titleX = (w - title.getWidth()) / 2f;
        float titleY = bar + h * 0.175f;
        title.setPosition(titleX, titleY);
        titleShadow.setPosition(titleX + 2.5f, titleY - 2.5f);

        float capW = Math.min(w * 0.76f, 980f);
        float capX = (w - capW) / 2f;
        float capY = bar + h * 0.02f;
        float capH = h * 0.145f;

        caption.setText(visibleCaption);
        caption.setColor(0.97f, 0.97f, 0.99f, fade);
        caption.setFontScale(1.08f);
        caption.setBounds(capX, capY, capW, capH);

        captionShadow.setText(visibleCaption);
        captionShadow.setColor(0f, 0f, 0f, 0.90f * fade);
        captionShadow.setFontScale(1.08f);
        captionShadow.setBounds(capX + 2f, capY - 2f, capW, capH);

        String modeTag = media.isPlayingAnimatedClip() ? "  [CLIP]" : "";
        shotCounter.setText("Scene " + (shotIndex + 1) + "/" + shots.size() + modeTag + (paused ? "  [PAUSED - Space to Play]" : ""));
        shotCounter.pack();
        shotCounter.setPosition(18f, (bar - shotCounter.getHeight()) / 2f);

        // Bottom control bar layout
        float btnH = Math.min(38f, bar - 12f);
        float btnY = (bar - btnH) / 2f;
        btnSkip.setSize(112f, btnH);
        btnSkip.setPosition(w - btnSkip.getWidth() - 16f, btnY);
        btnVoice.setSize(124f, btnH);
        btnVoice.setPosition(btnSkip.getX() - btnVoice.getWidth() - 8f, btnY);
        btnNext.setSize(98f, btnH);
        btnNext.setPosition(btnVoice.getX() - btnNext.getWidth() - 8f, btnY);
        btnPause.setSize(98f, btnH);
        btnPause.setPosition(btnNext.getX() - btnPause.getWidth() - 8f, btnY);
        btnPrev.setSize(98f, btnH);
        btnPrev.setPosition(btnPause.getX() - btnPrev.getWidth() - 8f, btnY);
    }

    private void drawLightningBolt(float startX, float startY, float endY, float alpha) {
        shapes.setColor(0.82f, 0.94f, 1.0f, MathUtils.clamp(alpha, 0f, 1f));
        float x = startX, y = startY;
        int steps = 7;
        float dy = (startY - endY) / steps;
        for (int i = 0; i < steps; i++) {
            float nx = x + (((i % 2 == 0) ? 1 : -1) * (18f + (i * 7) % 24));
            float ny = y - dy;
            shapes.rectLine(x, y, nx, ny, 3.0f - i * 0.25f);
            x = nx;
            y = ny;
        }
    }

    private float[] tintFor(EndingScript.Mood m) {
        switch (m) {
            case NIGHT: return new float[]{0.78f, 0.86f, 1.00f};
            case STORM: return new float[]{0.82f, 0.88f, 0.98f};
            case FIRE:  return new float[]{1.00f, 0.92f, 0.84f};
            case ASH:   return new float[]{0.76f, 0.75f, 0.78f};
            case DAWN:  return new float[]{1.00f, 0.97f, 0.90f};
            case GOLD:
            default:    return new float[]{1.00f, 0.98f, 0.92f};
        }
    }

    private Color titleColor(EndingScript.Mood m, float a) {
        switch (m) {
            case NIGHT:
            case STORM: return new Color(0.68f, 0.90f, 1.00f, a);
            case FIRE:  return new Color(1.00f, 0.68f, 0.34f, a);
            case ASH:   return new Color(0.84f, 0.82f, 0.86f, a);
            default:    return new Color(1.00f, 0.84f, 0.38f, a);
        }
    }

    private void drawWeather(EndingScript.Mood mood, float delta, float w, float h, float fade) {
        boolean snow = mood == EndingScript.Mood.NIGHT || mood == EndingScript.Mood.STORM;
        boolean embers = mood == EndingScript.Mood.FIRE;
        boolean ash = mood == EndingScript.Mood.ASH;
        for (int i = 0; i < PARTICLES; i++) {
            if (!paused && delta > 0f) {
                float sway = MathUtils.sin(totalTime * 1.1f + pp[i]) * 26f;
                if (snow) {
                    py[i] -= (65f + 140f * pv[i]) * delta * (mood == EndingScript.Mood.STORM ? 1.8f : 1.1f);
                    px[i] += (mood == EndingScript.Mood.STORM ? 165f : 32f) * delta + sway * delta;
                } else if (embers) {
                    py[i] += (55f + 125f * pv[i]) * delta;
                    px[i] += sway * delta;
                } else if (ash) {
                    py[i] -= (22f + 42f * pv[i]) * delta;
                    px[i] += sway * 0.5f * delta;
                } else {
                    py[i] += (14f + 26f * pv[i]) * delta;
                    px[i] += sway * 0.35f * delta;
                }
                if (py[i] < -12f || py[i] > h + 12f || px[i] > w + 12f || px[i] < -12f) {
                    respawn(i, false);
                    py[i] = (embers || mood == EndingScript.Mood.DAWN || mood == EndingScript.Mood.GOLD) ? -10f : h + 10f;
                }
            }
            if (snow) batch.setColor(0.92f, 0.97f, 1f, 0.78f * fade);
            else if (embers) batch.setColor(1f, 0.52f + 0.35f * pv[i], 0.14f, 0.85f * fade);
            else if (ash) batch.setColor(0.72f, 0.70f, 0.72f, 0.55f * fade);
            else batch.setColor(1f, 0.90f, 0.55f, 0.50f * fade);
            batch.draw(pixel, px[i], py[i], ps[i], ps[i]);
        }
    }

    private void showStandings() {
        if (standingsShown) return;
        standingsShown = true;
        media.stopVoice(game == null ? null : game.getMusicManager());
        title.remove();
        titleShadow.remove();
        caption.remove();
        captionShadow.remove();
        shotCounter.remove();
        btnPrev.remove();
        btnPause.remove();
        btnNext.remove();
        btnVoice.remove();
        btnSkip.remove();

        Table root = new Table();
        standingsRoot = root;
        root.setFillParent(true);
        root.setBackground(skin.newDrawable("white", new Color(0.04f, 0.05f, 0.09f, 0.98f)));
        root.pad(24f);

        Label head = new Label(kind.headline, skin);
        head.setFontScale(1.8f);
        head.setColor(kind == EndingScript.Kind.DAWN || kind == EndingScript.Kind.THRONE
            ? UiTheme.GOLD : new Color(0.72f, 0.88f, 1f, 1f));
        root.add(head).padTop(18f).padBottom(6f).row();

        Label outcome = new Label("Outcome: " + record.getFinalGameResult() + "     |     Duration: " + record.getGameDuration(), skin);
        outcome.setFontScale(0.85f);
        outcome.setColor(UiTheme.MUTED);
        root.add(outcome).padBottom(18f).row();

        Table board = new Table(skin);
        board.setBackground(skin.newDrawable("white", new Color(0.10f, 0.12f, 0.17f, 1f)));
        board.pad(10f);
        addHeaderCell(board, "Rank");
        addHeaderCell(board, "Player");
        addHeaderCell(board, "Score");
        addHeaderCell(board, "Attacks (won)");
        addHeaderCell(board, "Attacked");
        addHeaderCell(board, "Status");
        board.row();
        java.util.Map<String, int[]> battles = mediator.battleStatsByPlayer();

        for (PlayerResult r : record.getPlayerResults()) {
            Label statusLbl = new Label(r.getStatus().toString(), skin);
            statusLbl.setColor(r.getStatus() == PlayerResult.PlayerStatus.WINNER ? UiTheme.GOLD
                : r.getStatus() == PlayerResult.PlayerStatus.SURVIVED ? UiTheme.GOOD : UiTheme.BAD);
            Label name = new Label(r.getUsername(), skin);
            if (r.getUsername().equals(playerName)) name.setColor(UiTheme.GOLD);
            board.add(new Label("#" + r.getFinalRank(), skin)).pad(8f);
            board.add(name).pad(8f);
            board.add(new Label(String.valueOf(r.getScore()), skin)).pad(8f);
            int[] b = battles.get(r.getUsername());
            board.add(new Label(b == null ? "-" : b[0] + " (" + b[1] + ")", skin)).pad(8f);
            board.add(new Label(b == null ? "-" : String.valueOf(b[2]), skin)).pad(8f);
            board.add(statusLbl).pad(8f).row();
        }

        ScrollPane scroll = new ScrollPane(board, skin);
        scroll.setFadeScrollBars(false);
        root.add(scroll).width(Math.min(780f, stage.getWidth() * 0.82f))
            .height(Math.min(420f, stage.getHeight() * 0.48f)).padBottom(22f).row();

        TextButton replay = new TextButton("Watch Cinematic Again", skin);
        replay.getLabel().setFontScale(0.88f);
        replay.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { restart(); }
        });
        TextButton leave = new TextButton("Return to Main Menu", skin,
            skin.has("primary", TextButton.TextButtonStyle.class) ? "primary" : "default");
        leave.getLabel().setFontScale(0.88f);
        leave.addListener(new ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) { mediator.finishGameForUser(); }
        });

        Table buttons = new Table();
        buttons.add(replay).minWidth(230f).height(44f).padRight(16f);
        buttons.add(leave).minWidth(250f).height(44f);
        root.add(buttons);
        stage.addActor(root);
        UiTheme.fadeIn(root);
    }

    private void addHeaderCell(Table board, String text) {
        Label l = new Label(text, skin);
        l.setColor(UiTheme.GOLD);
        l.setFontScale(0.95f);
        board.add(l).pad(8f).expandX();
    }

    private void restart() {
        if (standingsRoot != null) {
            standingsRoot.remove();
            standingsRoot = null;
        }
        shotIndex = 0;
        shotTime = 0f;
        totalTime = 0f;
        failed = false;
        standingsShown = false;
        addFilmActors();
        loadCurrentShotMedia();
    }

    @Override
    public void show() {
        InputMultiplexer mux = new InputMultiplexer(stage, new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (standingsShown) return false;
                if (keycode == Input.Keys.ESCAPE) { showStandings(); return true; }
                if (keycode == Input.Keys.SPACE || keycode == Input.Keys.P) { togglePause(); return true; }
                if (keycode == Input.Keys.LEFT) { prevShot(); return true; }
                if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.ENTER) { nextShot(); return true; }
                return false;
            }
        });
        Gdx.input.setInputProcessor(mux);
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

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
        shapes.dispose();
        pixel.dispose();
    }
}
