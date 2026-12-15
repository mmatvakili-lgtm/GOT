package com.yourname.got.screens;

import com.yourname.got.logic.util.GameLog;
import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.actions.SequenceAction;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Container;
import com.badlogic.gdx.scenes.scene2d.ui.Dialog;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.utils.Scaling;
import com.yourname.got.logic.login.*;
import com.yourname.got.logic.model.*;
import com.yourname.got.logic.model.Building.Port;
import com.yourname.got.logic.util.BattleEvent;
import com.yourname.got.logic.util.EventTextLog;
import com.yourname.got.logic.util.EventRoundUpdate;
import com.yourname.got.logic.util.EventHeroDuel;
import com.badlogic.gdx.scenes.scene2d.utils.*;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.yourname.got.GoTGame;
import com.yourname.got.logic.Balance.BuildingManager;
import com.yourname.got.logic.enums.*;
import com.yourname.got.logic.model.Army.ArmyManager;
import com.badlogic.gdx.scenes.scene2d.ui.SplitPane;
import com.yourname.got.logic.model.Army.KingdomSoldierRegistry;
import com.yourname.got.logic.model.Army.SoldierUnit;
import com.yourname.got.logic.model.Building.Building;
import com.yourname.got.logic.util.MyLinkedList;
import com.yourname.got.logic.util.ResourceItem;
import com.yourname.got.logic.util.Result;
import com.yourname.got.logic.util.Transaction;
import com.yourname.got.mediator.GameMediator;
import java.awt.Point;
import com.badlogic.gdx.scenes.scene2d.ui.TextArea;
import java.io.FileInputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Method;
import java.util.*;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import com.badlogic.gdx.graphics.Color;
import com.yourname.got.mediator.GameMessageListener;
import org.jetbrains.annotations.NotNull;
import static com.yourname.got.logic.login.GameFileUtility.getBuildingTexture;
import com.badlogic.gdx.math.Vector2;

import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The battle replay window (moved out of GamePlayScreen unchanged). It only needs the skin, the stage, the mediator and
 * three small helpers of the screen, which are handed in.
 */
public class BattleReplayWindow {
    private final Skin skin;
    private final Stage stage;
    private final GameMediator mediator;
    private final Consumer<String> onError;
    private final Function<String, String> formatter;
    private final BiFunction<String, Integer, TextureRegionDrawable> drawables;

    public BattleReplayWindow(Skin skin, Stage stage, GameMediator mediator, Consumer<String> onError,
                              Function<String, String> formatter, BiFunction<String, Integer, TextureRegionDrawable> drawables) {
        this.skin = skin;
        this.stage = stage;
        this.mediator = mediator;
        this.onError = onError;
        this.formatter = formatter;
        this.drawables = drawables;
    }

public void open(final GameMediator.BattleHistoryInfo historyInfo) {
    if (historyInfo == null || historyInfo.replayFilePath == null || historyInfo.replayFilePath.equals("N/A")) {
        onError.accept("Replay file not found.");
        return;
    }

    ReplayData replayData = mediator.loadReplayLog(historyInfo.replayFilePath);
    if (replayData == null || replayData.getEvents() == null || replayData.getEvents().isEmpty()) {
        onError.accept("Replay data is corrupted or empty.");
        return;
    }

    final MyLinkedList<BattleEvent> events = replayData.getEvents();
    final String attackerName = (replayData.getAttackerName() != null ? replayData.getAttackerName() : "Attacker");
    final String defenderName = (replayData.getDefenderName() != null ? replayData.getDefenderName() : "Defender");

    final Dialog panel = new Dialog("Battle Replay", skin, "default");
    panel.setModal(true);
    UiTheme.darkBackground(skin, panel);
    // --- تغییر ۱: افزایش سایز کلی پنل ---
    float pw = Math.min(1280f, stage.getWidth() * 0.94f);
    float ph = Math.min(880f, stage.getHeight() * 0.92f);
    panel.setSize(pw, ph);
    panel.setPosition((stage.getWidth() - pw) / 2f, (stage.getHeight() - ph) / 2f);

    // --- بخش ۱: هدر و نوارهای سلامتی ---
    Table topTable = new Table();
    topTable.pad(10);

    Label lblAtk = new Label("[ATK] " + attackerName, skin);
    lblAtk.setColor(Color.ORANGE);
    lblAtk.setFontScale(1.2f); // فونت بزرگتر

    Label lblDef = new Label("[DEF] " + defenderName, skin);
    lblDef.setColor(Color.CYAN);
    lblDef.setFontScale(1.2f); // فونت بزرگتر

    ProgressBar.ProgressBarStyle atkBarStyle = new ProgressBar.ProgressBarStyle();
    atkBarStyle.background = skin.newDrawable("white", new Color(0.15f, 0.16f, 0.20f, 1f));
    atkBarStyle.background.setMinHeight(20f);
    atkBarStyle.knobBefore = skin.newDrawable("white", new Color(0.95f, 0.50f, 0.15f, 1f));
    atkBarStyle.knobBefore.setMinHeight(20f);

    ProgressBar.ProgressBarStyle defBarStyle = new ProgressBar.ProgressBarStyle();
    defBarStyle.background = skin.newDrawable("white", new Color(0.15f, 0.16f, 0.20f, 1f));
    defBarStyle.background.setMinHeight(20f);
    defBarStyle.knobBefore = skin.newDrawable("white", new Color(0.22f, 0.72f, 0.95f, 1f));
    defBarStyle.knobBefore.setMinHeight(20f);

    // The bars show the real strength of both armies at every moment. When the replay carries army pictures
    // (EventArmyState) they are the source; older replays fall back to the round updates. The full length of each bar
    // is the largest value that side ever had, and the last picture of a battle empties the side that lost.
    final boolean armyStatesPresent = hasArmyStates(events);
    long maxAtkHp = 1, maxDefHp = 1;
    for (BattleEvent e : events) {
        long[] v = barValues(e, armyStatesPresent);
        if (v != null) { maxAtkHp = Math.max(maxAtkHp, v[0]); maxDefHp = Math.max(maxDefHp, v[1]); }
    }

    final ProgressBar attackerHealthBar = new ProgressBar(0, maxAtkHp, 1, false, atkBarStyle);
    attackerHealthBar.setValue(maxAtkHp);
    final ProgressBar defenderHealthBar = new ProgressBar(0, maxDefHp, 1, false, defBarStyle);
    defenderHealthBar.setValue(maxDefHp);
    final Label atkHpLabel = new Label("", skin);
    final Label defHpLabel = new Label("", skin);
    atkHpLabel.setFontScale(0.75f);
    defHpLabel.setFontScale(0.75f);
    atkHpLabel.setColor(Color.ORANGE);
    defHpLabel.setColor(Color.CYAN);
    final long[] barMax = {maxAtkHp, maxDefHp};
    final long[] barNow = {maxAtkHp, maxDefHp};
    final Runnable refreshBarLabels = () -> {
        atkHpLabel.setText("HP " + barNow[0] + " / " + barMax[0]);
        defHpLabel.setText("HP " + barNow[1] + " / " + barMax[1]);
    };
    refreshBarLabels.run();
    final BarUpdater bars = (ev) -> {
        long[] v = barValues(ev, armyStatesPresent);
        if (v == null) return;
        barNow[0] = Math.max(0, Math.min(barMax[0], v[0]));
        barNow[1] = Math.max(0, Math.min(barMax[1], v[1]));
        attackerHealthBar.setValue(barNow[0]);
        defenderHealthBar.setValue(barNow[1]);
        refreshBarLabels.run();
    };
    // -------------------------------------------------------------------------

    // چیدمان ردیف اول (نام‌ها)
    topTable.add(lblAtk).left().padBottom(5);
    topTable.add().expandX();
    topTable.add(lblDef).right().padBottom(5).row();

    // چیدمان ردیف دوم (نوارها)
    // عرض نوارها را به 350 افزایش دادیم
    Table atkBox = new Table();
    atkBox.add(attackerHealthBar).width(350).row();
    atkBox.add(atkHpLabel).left();
    Table defBox = new Table();
    defBox.add(defenderHealthBar).width(350).row();
    defBox.add(defHpLabel).right();
    topTable.add(atkBox).left();
    Label vsLabel = new Label(" VS ", skin);
    vsLabel.setFontScale(1.5f);
    vsLabel.setColor(Color.LIGHT_GRAY);
    topTable.add(vsLabel).pad(10);
    topTable.add(defBox).right();

    // --- بخش ۲: ناحیه لاگ (Log Area) ---
    final Table logTable = new Table();
    logTable.top().left();

    final ScrollPane logScroll = new ScrollPane(logTable, skin);
    logScroll.setFadeScrollBars(false);
    logScroll.setScrollingDisabled(true, false); // the log is as wide as its box and its lines wrap: nothing is cut off

    panel.getContentTable().add(topTable).growX().padBottom(15).row();

    Table logContainer = new Table(skin);
    logContainer.setBackground(skin.newDrawable("white", new Color(0, 0, 0, 0.6f)));
    // --- تغییر ۳: افزایش ارتفاع اسکرول ---
    logContainer.add(logScroll).expand().fill().pad(10).minHeight(450); // ارتفاع بیشتر

    // Visual part of the replay: a small map of the defender's kingdom next to the text log. It is fed by the
    // structured events (setup / target / destroyed) in the playback loop below.
    final BattlefieldView battlefield = new BattlefieldView(skin,
        (buildingName, buildingLevel) -> drawables.apply(buildingName, Math.max(0, buildingLevel - 1)), 34f);
    Table battlefieldBox = new Table(skin);
    battlefieldBox.setBackground(skin.newDrawable("white", new Color(0f, 0f, 0f, 0.6f)));
    Label battlefieldTitle = new Label("Battlefield", skin);
    battlefieldTitle.setFontScale(0.8f);
    battlefieldBox.add(battlefieldTitle).padTop(6f).row();
    battlefieldBox.add(battlefield).size(battlefield.getWidth(), battlefield.getHeight()).pad(8f).row();

    // Both armies, unit by unit (soldiers left, losses, health) - fed by the army-state events of newer replays.
    final ArmyStatusPanel armyPanel = new ArmyStatusPanel(skin);
    armyPanel.add(new Label("Armies appear when the fighting starts.", skin)).left();
    ScrollPane armyScroll = new ScrollPane(armyPanel, skin);
    armyScroll.setFadeScrollBars(false);
    armyScroll.setScrollingDisabled(true, false);
    Table armyBox = new Table(skin);
    armyBox.setBackground(skin.newDrawable("white", new Color(0f, 0f, 0f, 0.6f)));
    armyBox.add(armyScroll).width(battlefield.getWidth() + 16f).height(185f).pad(6f);

    Table leftColumn = new Table();
    leftColumn.add(battlefieldBox).row();
    leftColumn.add(armyBox).padTop(8f).row();

    Table replayBody = new Table();
    replayBody.add(leftColumn).top().padRight(10f);
    replayBody.add(logContainer).expand().fill();
    panel.getContentTable().add(replayBody).expand().fill().row();

    // --- بخش ۳: کنترلر پخش ---
    final boolean[] isPaused = {false};
    final float[] playSpeed = {1.0f};
    final float baseDelay = 0.8f;
    final int[] currentIndex = {0};
    final float[] timeToNextEvent = {0.5f};
    final boolean[] stepPending = {false}; // "Step" while paused: play until the next text event is shown

    final Slider timeline = new Slider(0, events.size(), 1, false, skin);
    final boolean[] programmatic = {false};
    final boolean[] ended = {false}; // the "END OF BATTLE" line was added (the driver stays alive so a seek can resume)

    final ReplayCutInOverlay cutIn = new ReplayCutInOverlay(skin, stage);
    final boolean[] openingCutInShown = {false};

    Action replayDriver = new Action() {
        @Override
        public boolean act(float delta) {
            if (isPaused[0] && !stepPending[0]) return false;

            if (cutIn.isShowing()) return false;
            if (!openingCutInShown[0] && playSpeed[0] < 50f) {
                openingCutInShown[0] = true;
                cutIn.showOpeningClash(attackerName, defenderName);
                return false;
            }

            if (stepPending[0]) timeToNextEvent[0] = 0f;
            timeToNextEvent[0] -= delta * playSpeed[0];
            if (timeToNextEvent[0] <= 0f) {
                if (currentIndex[0] >= events.size()) {
                    // پایان
                    if (ended[0]) return false;
                    ended[0] = true;
                    Table endRow = new Table(skin);
                    endRow.setBackground(skin.newDrawable("white", new Color(0.2f, 0.2f, 0.2f, 0.8f)));
                    Label endLabel = new Label("--- END OF BATTLE ---", skin);
                    endLabel.setColor(Color.GOLD);
                    endLabel.setFontScale(1.2f);
                    endRow.add(endLabel).pad(15);

                    stepPending[0] = false;
                    logTable.add(endRow).growX().padTop(20).row();
                    try {
                        logTable.add(buildSummary(events, attackerName, defenderName)).growX().padTop(10).row();
                    } catch (RuntimeException ex) {
                        GameLog.error("Replay summary skipped: " + ex);
                    }
                    logScroll.layout();
                    logScroll.setScrollPercentY(1.0f);
                    return false;
                }

                BattleEvent event = events.get(currentIndex[0]++);
                programmatic[0] = true;
                timeline.setValue(currentIndex[0]);
                programmatic[0] = false;
                battlefield.setPlaybackSpeed(playSpeed[0]);
                battlefield.handle(event);
                if (event instanceof com.yourname.got.logic.util.EventArmyState armyState) {
                    armyPanel.show(armyState);
                }
                bars.accept(event);
                if (event instanceof com.yourname.got.logic.util.VisualEvent visual) {
                    // Pictures only (army state / walking / blows): they have no text line; some wait a moment.
                    timeToNextEvent[0] = visual.pauseSeconds();
                    if (visual.pauseSeconds() > 0f) stepPending[0] = false;
                    return false;
                }
                if (event instanceof com.yourname.got.logic.util.EventBattleSetup
                        || event instanceof com.yourname.got.logic.util.EventBuildingFocus
                        || event instanceof com.yourname.got.logic.util.EventBuildingDestroyed) {
                    // Map-only events take no time of their own: the text event next to them sets the pace.
                    timeToNextEvent[0] = 0f;
                    return false;
                }
                addEventToLogTable(logTable, event, skin, attackerHealthBar, defenderHealthBar);
                bars.accept(event);

                if (event instanceof EventHeroDuel duel && playSpeed[0] < 50f) {
                    cutIn.showHeroDuel(duel.attackerHero, duel.defenderHero, duel.attackerWon);
                }

                stepPending[0] = false;

                logScroll.layout();
                logScroll.setScrollPercentY(1.0f);
                timeToNextEvent[0] = baseDelay;
            }
            return false;
        }
    };
    stage.addAction(replayDriver);

    // دکمه‌های کنترل
    Table controls = new Table();
    TextButton btnPause = new TextButton("Pause", skin);
    btnPause.addListener(new ChangeListener() { @Override public void changed(ChangeEvent e, Actor a) {
        isPaused[0] = !isPaused[0];
        btnPause.setText(isPaused[0] ? "Resume" : "Pause");
    }});

    TextButton btnSpeed = new TextButton("Speed: 1x", skin);
    btnSpeed.addListener(new ChangeListener() {
        @Override public void changed(ChangeEvent e, Actor a) {
            if(playSpeed[0] == 0.5f) { playSpeed[0]=1f; btnSpeed.setText("Speed: 1x"); }
            else if(playSpeed[0] == 1f) { playSpeed[0]=2f; btnSpeed.setText("Speed: 2x"); }
            else if(playSpeed[0] == 2f) { playSpeed[0]=4f; btnSpeed.setText("Speed: 4x"); }
            else if(playSpeed[0] == 4f) { playSpeed[0]=8f; btnSpeed.setText("Speed: 8x"); }
            else if(playSpeed[0] == 8f) { playSpeed[0]=16f; btnSpeed.setText("Speed: 16x"); }
            else { playSpeed[0]=0.5f; btnSpeed.setText("Speed: 0.5x"); }
        }
    });

    TextButton btnStep = new TextButton("Step", skin);
    btnStep.addListener(new ChangeListener() { @Override public void changed(ChangeEvent e, Actor a) {
        // Step works while paused (it pauses first, so one click = one event).
        if (!isPaused[0]) { isPaused[0] = true; btnPause.setText("Resume"); }
        stepPending[0] = true;
    }});

    TextButton btnSkip = new TextButton("Skip to end", skin);
    btnSkip.addListener(new ChangeListener() { @Override public void changed(ChangeEvent e, Actor a) {
        isPaused[0] = false;
        btnPause.setText("Pause");
        playSpeed[0] = 1000f; // one event per frame, i.e. practically instant
        btnSpeed.setText("Speed: max");
        cutIn.dismiss();
    }});

    // Jump to any moment of the battle: the picture is rebuilt by replaying the events up to there at once.
    timeline.addListener(new ChangeListener() { @Override public void changed(ChangeEvent e, Actor a) {
        if (programmatic[0]) return;
        int target = (int) timeline.getValue();
        battlefield.reset();
        armyPanel.reset();
        armyPanel.add(new Label("...", skin)).left();
        logTable.clearChildren();
        barNow[0] = barMax[0];
        barNow[1] = barMax[1];
        attackerHealthBar.setValue(barNow[0]);
        defenderHealthBar.setValue(barNow[1]);
        refreshBarLabels.run();
        battlefield.setPlaybackSpeed(1000f);
        int i = 0;
        for (BattleEvent ev : events) {
            if (i++ >= target) break;
            battlefield.handle(ev);
            bars.accept(ev);
            if (ev instanceof com.yourname.got.logic.util.EventArmyState st) armyPanel.show(st);
            if (!(ev instanceof com.yourname.got.logic.util.VisualEvent)
                    && !(ev instanceof com.yourname.got.logic.util.EventBattleSetup)
                    && !(ev instanceof com.yourname.got.logic.util.EventBuildingFocus)
                    && !(ev instanceof com.yourname.got.logic.util.EventBuildingDestroyed)) {
                addEventToLogTable(logTable, ev, skin, attackerHealthBar, defenderHealthBar);
            }
        }
        battlefield.act(1000f); // let every animation finish so the picture shows the final state of that moment
        logScroll.layout();
        logScroll.setScrollPercentY(1.0f);
        currentIndex[0] = target;
        ended[0] = false;
        timeToNextEvent[0] = 0.3f;
    }});
    panel.getContentTable().add(timeline).growX().padTop(6f).row();

    controls.add(btnPause).minWidth(140).height(44).pad(6);
    controls.add(btnStep).minWidth(110).height(44).pad(6);
    controls.add(btnSpeed).minWidth(165).height(44).pad(6);
    controls.add(btnSkip).minWidth(175).height(44).pad(6);

    // Keyboard: Space = pause / resume, Right arrow = one step, Home = back to the start, End = skip to the end.
    final InputListener keys = new InputListener() {
        @Override public boolean keyDown(InputEvent event, int keycode) {
            if (keycode == Input.Keys.SPACE) { btnPause.fire(new ChangeListener.ChangeEvent()); return true; }
            if (keycode == Input.Keys.RIGHT) { btnStep.fire(new ChangeListener.ChangeEvent()); return true; }
            if (keycode == Input.Keys.END) { btnSkip.fire(new ChangeListener.ChangeEvent()); return true; }
            if (keycode == Input.Keys.HOME) { timeline.setValue(0); return true; }
            return false;
        }
    };
    stage.addListener(keys);
    Label hint = new Label("Space: pause   Right: step   Home: restart   End: skip", skin);
    hint.setFontScale(0.65f);
    hint.setColor(Color.LIGHT_GRAY);
    panel.getButtonTable().add(hint).padBottom(4f).row();
    panel.getButtonTable().add(controls).row();
    TextButton closeBtn = new TextButton("Close", skin);
    closeBtn.addListener(new ChangeListener() {
        @Override
        public void changed(ChangeEvent event, Actor actor) {
            stage.getRoot().removeAction(replayDriver);
            stage.removeListener(keys);
            panel.remove();
            cutIn.dismiss();
        }
    });
    panel.getButtonTable().add(closeBtn).width(200).height(50).padTop(10);

    panel.show(stage);
}

    /** The end-of-battle card: who won, what each side lost, what fell and what was looted. Built only from the replay events. */
    private Table buildSummary(MyLinkedList<BattleEvent> events, String atkName, String defName) {
        com.yourname.got.logic.util.EventArmyState first = null, last = null;
        int destroyed = 0;
        java.util.Map<String, Integer> loot = new java.util.LinkedHashMap<>();
        for (BattleEvent e : events) {
            if (e instanceof com.yourname.got.logic.util.EventArmyState st) { if (first == null) first = st; last = st; }
            if (e instanceof com.yourname.got.logic.util.EventBuildingDestroyed d) {
                destroyed++;
                if (d.lootType != null && d.lootAmount > 0) loot.merge(d.lootType, d.lootAmount, Integer::sum);
            }
        }
        Table t = new Table(skin);
        t.setBackground(skin.newDrawable("white", new Color(0.16f, 0.18f, 0.24f, 0.95f)));
        t.pad(12f);
        int outcome = last != null ? last.outcome : 0;
        String result = outcome == 1 ? "VICTORY - " + atkName + " broke the defence"
            : outcome == 2 ? "DEFEAT - " + defName + " held the line" : "Battle over";
        Label head = new Label(result, skin);
        head.setFontScale(1.1f);
        head.setColor(outcome == 1 ? Color.GOLD : outcome == 2 ? Color.CYAN : Color.LIGHT_GRAY);
        t.add(head).colspan(2).left().padBottom(8f).row();
        if (first != null && last != null) {
            t.add(sideLosses("Attackers (" + atkName + ")", Color.ORANGE, first.attackers, last.attackers)).top().left().padRight(30f);
            t.add(sideLosses("Defenders (" + defName + ")", Color.CYAN, first.defenders, last.defenders)).top().left().row();
        }
        Label extra = new Label("Buildings destroyed: " + destroyed
            + (loot.isEmpty() ? "" : "     Loot: " + loot.toString().replaceAll("[{}]", "").replace("=", " ")), skin);
        extra.setFontScale(0.85f);
        extra.setColor(Color.LIGHT_GRAY);
        extra.setWrap(true);
        t.add(extra).colspan(2).growX().padTop(8f).row();
        return t;
    }

    private Table sideLosses(String title, Color color, java.util.List<com.yourname.got.logic.util.EventArmyState.Unit> start,
                             java.util.List<com.yourname.got.logic.util.EventArmyState.Unit> end) {
        Table t = new Table(skin);
        Label h = new Label(title, skin);
        h.setFontScale(0.85f);
        h.setColor(color);
        t.add(h).left().padBottom(3f).row();
        java.util.Map<String, Integer> before = new java.util.LinkedHashMap<>(), after = new java.util.HashMap<>();
        for (var u : start) before.merge(u.type, u.count, Integer::sum);
        for (var u : end) after.merge(u.type, u.count, Integer::sum);
        if (before.isEmpty()) {
            Label none = new Label("No soldiers", skin);
            none.setFontScale(0.8f);
            t.add(none).left().row();
        }
        for (var en : before.entrySet()) {
            int left = after.getOrDefault(en.getKey(), 0);
            Label l = new Label(en.getKey() + ": " + en.getValue() + " -> " + left + "  (lost " + (en.getValue() - left) + ")", skin);
            l.setFontScale(0.8f);
            l.setColor(ArmyStatusPanel.colorOf(en.getKey()));
            t.add(l).left().row();
        }
        return t;
    }

    private interface BarUpdater { void accept(BattleEvent ev); }

    private static boolean hasArmyStates(MyLinkedList<BattleEvent> events) {
        for (BattleEvent e : events) if (e instanceof com.yourname.got.logic.util.EventArmyState) return true;
        return false;
    }

    /** {attackers' strength, defenders' strength} after this event, or null if it says nothing about the armies. */
    private static long[] barValues(BattleEvent e, boolean fromArmyStates) {
        if (fromArmyStates) {
            if (!(e instanceof com.yourname.got.logic.util.EventArmyState st)) return null;
            long a = 0, d = 0;
            for (var u : st.attackers) a += Math.max(0, u.health);
            for (var u : st.defenders) d += Math.max(0, u.health);
            if (st.outcome == 1) d = 0; // the defenders lost
            else if (st.outcome == 2) a = 0; // the attackers lost
            return new long[]{a, d};
        }
        if (e instanceof EventRoundUpdate r) return new long[]{Math.max(0, r.attackerTotalHealth), Math.max(0, r.defenderTotalHealth)};
        return null;
    }

    private void addEventToLogTable(Table logTable, BattleEvent event, Skin skin, ProgressBar atkBar, ProgressBar defBar) {
        Table row = new Table(skin);
        row.pad(5);

        if (event instanceof EventTextLog) {
            String msg = ((EventTextLog) event).message;

            // فیلتر کردن پیام‌های فنی
            if (msg.contains("calc") || msg.contains("totalDamage")) return;

            // ترجمه و تمیز کردن متن (تبدیل به انگلیسی)
            String displayMsg = formatter.apply(msg);

            Label lbl = new Label(displayMsg, skin);
            lbl.setWrap(true);

            // رنگ‌بندی بر اساس محتوا (انگلیسی)
            if (displayMsg.contains("Started") || displayMsg.contains("Round")) {
                row.setBackground(skin.newDrawable("white", new Color(0, 0.5f, 0, 0.3f)));
                lbl.setColor(Color.WHITE);
                lbl.setFontScale(1.0f);
            }
            else if (displayMsg.contains("Attacker") || displayMsg.contains("Attackers")) {
                lbl.setColor(new Color(1f, 0.7f, 0.7f, 1f)); // قرمز روشن
                Label tag = new Label("[ATK]", skin); // جایگزین شمشیر
                tag.setColor(Color.ORANGE);
                row.add(tag).padRight(10);
            }
            else if (displayMsg.contains("Defender") || displayMsg.contains("Defenders") || displayMsg.contains("Archers")) {
                lbl.setColor(new Color(0.7f, 0.8f, 1f, 1f)); // آبی روشن
                Label tag = new Label("[DEF]", skin); // جایگزین سپر
                tag.setColor(Color.CYAN);
                row.add(tag).padRight(10);
            }
            else if (displayMsg.contains("Victory") || displayMsg.contains("Defeated") || displayMsg.contains("Won")) {
                lbl.setColor(Color.GOLD);
                row.setBackground(skin.newDrawable("white", new Color(0.2f, 0.2f, 0, 0.5f)));
            } else {
                lbl.setColor(Color.LIGHT_GRAY);
            }

            row.add(lbl).growX().left();
            logTable.add(row).growX().padBottom(2).row();

        } else if (event instanceof EventRoundUpdate) {
            // the health bars are driven by BarUpdater (real army strength), not here

        } else if (event instanceof EventHeroDuel) {
            EventHeroDuel duel = (EventHeroDuel) event;
            Label lbl = new Label(">>> HERO DUEL: " + duel.attackerHero + " vs " + duel.defenderHero, skin);
            lbl.setColor(Color.ORANGE);
            lbl.setFontScale(1.1f);
            row.add(lbl).center();
            row.setBackground(skin.newDrawable("white", new Color(0.5f, 0, 0, 0.5f)));
            logTable.add(row).growX().padTop(10).padBottom(10).row();
        }
    }
}
