package com.yourname.got.screens;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.model.Army.SoldierLevels;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.mediator.GameMediator;

/** Extra > Kingdom Report: storage fill, army with levels, army power, food upkeep and how long the food lasts. Read-only. */
public class KingdomReportPanel extends Table {
    private static final SoldierType[] TYPES = {SoldierType.INFANTRY, SoldierType.ARCHER, SoldierType.CAVALRY};
    private final Skin skin;
    private final GameMediator mediator;
    private final Kingdom kingdom;
    private float since = 99f;

    public KingdomReportPanel(Skin skin, GameMediator mediator) {
        super(skin);
        this.skin = skin;
        this.mediator = mediator;
        this.kingdom = mediator.getCurrentKingdomForGuide();
        pad(14);
        refresh();
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        since += delta;
        if (since >= 1f) { since = 0f; refresh(); }
    }

    private Label line(String text, Color c) {
        Label l = new Label(text, skin);
        l.setColor(c);
        return l;
    }

    private void refresh() {
        clear();
        if (kingdom == null) { add(new Label("No kingdom.", skin)); return; }
        add(line("Storage", UiTheme.GOLD)).left().colspan(3).padBottom(4).row();
        for (String r : new String[]{"Wood", "Stone", "COIN", "Food"}) {
            int have = kingdom.getTotalResources(r), cap = kingdom.getTotalCapacity(r);
            int pct = cap > 0 ? Math.min(100, (int) Math.round(100.0 * have / cap)) : 0;
            Color c = cap > 0 && pct >= 95 ? UiTheme.WARN : Color.WHITE;
            add(line(r.equals("COIN") ? "Coin" : r, Color.WHITE)).left().minWidth(90);
            add(line(have + " / " + cap, c)).left().minWidth(170);
            add(line(pct + "%" + (cap > 0 && pct >= 95 ? "  FULL" : ""), c)).left().minWidth(100).row();
        }

        add(line("Army", UiTheme.GOLD)).left().colspan(3).padTop(14).padBottom(4).row();
        long upkeep = 0;
        double power = 0;
        int total = 0;
        for (SoldierType t : TYPES) {
            int n = mediator.getSoldierCountByType(t);
            total += n;
            upkeep += (long) n * t.foodPerHour;
            power += (double) n * t.power * SoldierLevels.multiplier(kingdom, t);
            int lvl = SoldierLevels.level(kingdom, t);
            add(line(t.name(), Color.WHITE)).left().minWidth(90);
            add(line(n + " soldiers", Color.WHITE)).left().minWidth(170);
            add(line("Lv " + lvl + (lvl > 1 ? " (+" + SoldierLevels.bonusPercentFor(lvl) + "%)" : ""), Color.WHITE)).left().minWidth(100).row();
        }
        add(line("Total: " + total + "    Attack power: " + Math.round(power), UiTheme.GOLD)).left().colspan(3).padTop(4).row();

        add(line("Food", UiTheme.GOLD)).left().colspan(3).padTop(14).padBottom(4).row();
        int food = kingdom.getTotalResources("Food");
        String lasts;
        Color fc = Color.WHITE;
        if (upkeep <= 0) lasts = "no upkeep (no soldiers)";
        else {
            double hours = (double) food / upkeep;
            lasts = "lasts about " + Math.round(hours) + " game hours without production";
            if (hours < 12) fc = UiTheme.BAD; else if (hours < 48) fc = UiTheme.WARN;
        }
        add(line("Army upkeep: " + upkeep + " food per game hour", Color.WHITE)).left().colspan(3).row();
        add(line("Stored food " + lasts, fc)).left().colspan(3).row();
    }
}
