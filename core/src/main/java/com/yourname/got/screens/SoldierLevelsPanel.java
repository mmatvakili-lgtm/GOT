package com.yourname.got.screens;

import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.login.GameFileUtility;
import com.yourname.got.logic.model.Army.SoldierLevels;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.Result;
import com.yourname.got.mediator.GameMediator;

/** Extra > Soldier Levels: one row per soldier type with its level, the bonus, the upgrade price and a countdown. */
public class SoldierLevelsPanel extends Table {
    private static final SoldierType[] TYPES = {SoldierType.INFANTRY, SoldierType.ARCHER, SoldierType.CAVALRY};

    private final Skin skin;
    private final GameMediator mediator;
    private final Kingdom kingdom;
    private final Label header, message;
    private final Table rows;
    private float since = 99f;

    public SoldierLevelsPanel(Skin skin, GameMediator mediator) {
        super(skin);
        this.skin = skin;
        this.mediator = mediator;
        this.kingdom = mediator.getCurrentKingdomForGuide();
        pad(14);
        header = new Label("", skin);
        header.setWrap(true);
        message = new Label("", skin);
        message.setWrap(true);
        rows = new Table(skin);
        add(header).width(640).left().padBottom(8).row();
        add(rows).left().row();
        add(message).width(640).left().padTop(8).row();
        refresh();
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        since += delta;
        if (since >= 1f) { since = 0f; refresh(); }
    }

    private void refresh() {
        rows.clear();
        if (kingdom == null) { header.setText("No kingdom."); return; }
        if (!SoldierLevels.enabled()) {
            header.setText("Soldier levels are switched off for this game.");
            return;
        }
        int barrack = SoldierLevels.barrackLevel(kingdom);
        header.setText("Barrack level: " + barrack + "   |   Training places: " + SoldierLevels.trainingPlaces(kingdom)
            + "   |   Training speed: +" + Math.round((SoldierLevels.trainSpeed(kingdom) - 1.0) * 100) + "%\n"
            + "A soldier level needs a Barrack of the same level. Upgrades apply to all soldiers of that type.");
        int speed = Math.max(1, mediator.getCurrentGameSpeed());
        for (final SoldierType t : TYPES) {
            int lvl = SoldierLevels.level(kingdom, t);
            Table r = new Table(skin);
            r.add(new Image(GameFileUtility.getBuildingTexture(t.name(), 0))).size(48).padRight(10);
            Label name = new Label(t.name() + "  Lv " + lvl + (lvl >= SoldierLevels.MAX_LEVEL ? " (max)" : "")
                + "\n+" + SoldierLevels.bonusPercentFor(lvl) + "% attack and toughness", skin);
            r.add(name).minWidth(250).left().padRight(10);

            TextButton btn;
            Label info;
            if (SoldierLevels.isUpgrading(kingdom, t)) {
                btn = new TextButton("Upgrading...", skin);
                btn.setDisabled(true);
                info = new Label("Ready in " + mediator.formatWorkSeconds((int) Math.ceil(SoldierLevels.remainingMillis(kingdom, t) / 1000.0)), skin);
            } else if (lvl >= SoldierLevels.MAX_LEVEL) {
                btn = new TextButton("Max", skin);
                btn.setDisabled(true);
                info = new Label("", skin);
            } else {
                int to = lvl + 1;
                int[] c = SoldierLevels.cost(t, to);
                btn = new TextButton("Upgrade to " + to, skin);
                String why = SoldierLevels.blocker(kingdom, t);
                btn.setDisabled(why != null);
                info = new Label(c[0] + " wood, " + c[2] + " coin, " + c[3] + " food  |  "
                    + mediator.formatWorkSeconds(SoldierLevels.seconds(t, to, speed))
                    + (why != null ? "\n" + why : ""), skin);
                info.setWrap(true);
                final SoldierType type = t;
                btn.addListener(new ClickListener() {
                    @Override public void clicked(InputEvent event, float x, float y) {
                        Result res = mediator.soldierLevelUpgrade(type);
                        message.setText(res.getMessage());
                        since = 99f;
                    }
                });
            }
            r.add(btn).minWidth(150).height(44).padRight(10);
            r.add(info).width(250).left();
            rows.add(r).left().padBottom(8).row();
        }
    }
}
