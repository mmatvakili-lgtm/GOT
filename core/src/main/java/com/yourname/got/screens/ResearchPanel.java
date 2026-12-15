package com.yourname.got.screens;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.research.Branch;
import com.yourname.got.logic.research.Effect;
import com.yourname.got.logic.research.Research;
import com.yourname.got.logic.research.ResearchState;
import com.yourname.got.logic.research.Tech;
import com.yourname.got.logic.util.Result;
import com.yourname.got.mediator.GameMediator;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The research screen: interactive tech tree with directional prerequisite/unlock highlighting,
 * color legend, castle requirement badges, clickable prerequisites & unlocks in the detail panel,
 * live research queue and active bonus summary.
 */
public class ResearchPanel extends Table {
    private static final float TIER_LABEL_W = 52f;
    private static final float NODE_W = 154f, NODE_H = 72f;
    private static final float SLOT_W = 164f, BRANCH_W = 344f, TIER_H = 108f;

    private static final Color LOCKED    = new Color(0.24f, 0.25f, 0.29f, 1f);
    private static final Color AVAILABLE = new Color(0.15f, 0.46f, 0.24f, 1f);
    private static final Color POOR      = new Color(0.60f, 0.39f, 0.11f, 1f);
    private static final Color QUEUED    = new Color(0.17f, 0.36f, 0.66f, 1f);
    private static final Color MAXED     = new Color(0.68f, 0.54f, 0.14f, 1f);

    private static final Color EDGE_DIM      = new Color(0.45f, 0.47f, 0.54f, 0.22f);
    private static final Color EDGE_MET_DIM  = new Color(0.32f, 0.72f, 0.42f, 0.40f);
    private static final Color EDGE_REQ_MET  = new Color(0.30f, 0.92f, 0.48f, 1f);
    private static final Color EDGE_REQ_MISS = new Color(1.00f, 0.38f, 0.36f, 1f);
    private static final Color EDGE_UNLOCK   = new Color(0.32f, 0.84f, 1.00f, 1f);

    private final Skin skin;
    private final GameMediator mediator;
    private final Kingdom kingdom;

    private final Map<Tech, Table> nodes = new EnumMap<>(Tech.class);
    private final Map<Tech, Label> pips = new EnumMap<>(Tech.class);
    private final Map<Tech, Label> castleBadges = new EnumMap<>(Tech.class);
    private final Map<Tech, Image> borders = new EnumMap<>(Tech.class);
    private final List<Edge> edges = new ArrayList<>();

    private final Group tree = new Group();
    private final Group edgeLayer = new Group();
    private final Group nodeLayer = new Group();

    private final Table detail = new Table();
    private final Table queueBox = new Table();
    private final Table summaryBox = new Table();
    private final Label resources;
    private final Label status;
    private Tech selected = Tech.TOOLS;
    private float sinceRefresh = 0f;

    /** One directed dependency line: from (prerequisite) -> to (unlocked technology). */
    private static final class Edge {
        final Tech from;
        final Tech to;
        final int requiredLevel;
        final Image bar;
        final Image arrowL;
        final Image arrowR;
        final Label badge;

        Edge(Tech from, Tech to, int requiredLevel, Image bar, Image arrowL, Image arrowR, Label badge) {
            this.from = from;
            this.to = to;
            this.requiredLevel = requiredLevel;
            this.bar = bar;
            this.arrowL = arrowL;
            this.arrowR = arrowR;
            this.badge = badge;
        }
    }

    public ResearchPanel(Skin skin, GameMediator mediator) {
        this.skin = skin;
        this.mediator = mediator;
        this.kingdom = mediator.getCurrentUser() == null ? null : mediator.getCurrentUser().getKingdom();
        UiTheme.darkBackground(skin, this);
        pad(14f);

        resources = new Label("", skin);
        resources.setFontScale(0.8f);
        status = new Label("", skin);
        status.setFontScale(0.75f);
        status.setWrap(true);

        buildTree();

        ScrollPane treeScroll = new ScrollPane(tree, skin);
        treeScroll.setFadeScrollBars(false);

        Table left = new Table();
        left.add(resources).left().padBottom(4f).row();
        left.add(legendBar()).left().padBottom(8f).row();
        left.add(branchHeaders()).left().padBottom(4f).row();
        left.add(treeScroll).width(TIER_LABEL_W + 3 * BRANCH_W + 12f).height(4 * TIER_H + 26f).row();
        left.add(queueBox).left().growX().padTop(8f).row();

        Table rightContent = new Table();
        rightContent.top().left();
        rightContent.add(detail).width(355f).top().left().row();
        rightContent.add(summaryBox).width(355f).top().left().padTop(12f).row();

        ScrollPane rightScroll = new ScrollPane(rightContent, skin);
        rightScroll.setFadeScrollBars(false);
        rightScroll.setScrollingDisabled(true, false);

        Table rightBox = new Table(skin);
        rightBox.setBackground(skin.newDrawable("white", new Color(0.11f, 0.12f, 0.16f, 0.95f)));
        rightBox.pad(10f);
        rightBox.add(rightScroll).width(365f).height(4 * TIER_H + 145f).top();

        add(left).top().padRight(12f);
        add(rightBox).top();
        row();
        add(status).colspan(2).left().growX().padTop(6f);

        if (!Research.enabled()) {
            status.setText("Research is switched off in this game (the admin can enable it). You can look at the tree, "
                + "but nothing can be researched and no bonus applies.");
            status.setColor(Color.SALMON);
        }
        refresh();
    }

    // ------------------------------------------------------------------ layout helpers
    private Table legendBar() {
        Table bar = new Table();
        bar.left();
        addLegendItem(bar, AVAILABLE, "Ready");
        addLegendItem(bar, POOR, "Need Resources");
        addLegendItem(bar, QUEUED, "In Queue");
        addLegendItem(bar, MAXED, "Maxed");
        addLegendItem(bar, LOCKED, "Locked");
        Label hint = new Label("  |  Click any tech: Green/Red = Requires, Cyan = Unlocks", skin);
        hint.setFontScale(0.62f);
        hint.setColor(Color.LIGHT_GRAY);
        bar.add(hint).padLeft(6f);
        return bar;
    }

    private void addLegendItem(Table bar, Color color, String text) {
        Image swatch = new Image(skin.newDrawable("white", color));
        bar.add(swatch).size(12f, 12f).padRight(4f);
        Label l = new Label(text, skin);
        l.setFontScale(0.62f);
        l.setColor(Color.LIGHT_GRAY);
        bar.add(l).padRight(10f);
    }

    private Table branchHeaders() {
        Table t = new Table();
        t.add().width(TIER_LABEL_W);
        for (Branch b : Branch.values()) {
            Table col = new Table(skin);
            col.setBackground(skin.newDrawable("white", branchTint(b, 0.16f)));
            col.pad(4f, 8f, 4f, 8f);
            Label title = new Label(b.label.toUpperCase(), skin);
            title.setFontScale(0.75f);
            title.setColor(branchColor(b));
            Label desc = new Label(b.description, skin);
            desc.setFontScale(0.60f);
            desc.setColor(Color.LIGHT_GRAY);
            desc.setWrap(true);
            col.add(title).left().row();
            col.add(desc).width(BRANCH_W - 24f).left();
            t.add(col).width(BRANCH_W - 8f).padRight(8f).left().top();
        }
        return t;
    }

    private static Color branchColor(Branch b) {
        return switch (b) {
            case ECONOMY -> new Color(0.95f, 0.85f, 0.35f, 1f);
            case MILITARY -> new Color(1f, 0.55f, 0.45f, 1f);
            case DEFENSE -> new Color(0.50f, 0.82f, 1f, 1f);
        };
    }

    private static Color branchTint(Branch b, float alpha) {
        Color c = branchColor(b);
        return new Color(c.r, c.g, c.b, alpha);
    }

    private static String shortEffect(Tech t) {
        String name = switch (t.effect) {
            case PRODUCTION -> "Mine Prod";
            case STORAGE -> "Storage Cap";
            case RESEARCH_SPEED -> "Research Spd";
            case TRAIN_SPEED -> "Train Spd";
            case MARCH_SPEED -> "March Spd";
            case ATTACK -> "Army Attack";
            case HEALTH -> "Army Tough";
            case LOOT -> "Raid Loot";
            case TOWER -> "Tower Dmg";
            case STRUCTURE -> "Building HP";
        };
        return "+" + t.perLevelPercent + "%/lv " + name;
    }

    private static List<Tech.Requirement> unlocksOf(Tech target) {
        List<Tech.Requirement> out = new ArrayList<>();
        for (Tech candidate : Tech.values()) {
            for (Tech.Requirement r : candidate.requirements()) {
                if (r.tech == target) {
                    // reuse Requirement to hold (unlockedTech, requiredLevelOfTarget)
                    out.add(new Tech.Requirement(candidate, r.level));
                }
            }
        }
        return out;
    }

    private float nodeX(Tech t) {
        int slot = 0;
        int countInTier = 0;
        for (Tech o : Tech.values()) {
            if (o.branch == t.branch && o.tier == t.tier) {
                if (o == t) slot = countInTier;
                countInTier++;
            }
        }
        float branchStart = TIER_LABEL_W + t.branch.ordinal() * BRANCH_W;
        if (countInTier == 1) {
            // Center single nodes in their branch column
            return branchStart + (BRANCH_W - 8f - NODE_W) / 2f;
        }
        return branchStart + 6f + slot * SLOT_W;
    }

    private float nodeY(Tech t, float height) {
        return height - (t.tier * TIER_H) + (TIER_H - NODE_H) / 2f - 4f;
    }

    private void buildTree() {
        float width = TIER_LABEL_W + 3 * BRANCH_W;
        float height = 4 * TIER_H + 16f;
        tree.setSize(width, height);
        edgeLayer.setSize(width, height);
        nodeLayer.setSize(width, height);

        // Subtle branch column backgrounds
        for (Branch b : Branch.values()) {
            Image colBg = new Image(skin.newDrawable("white", branchTint(b, 0.06f)));
            colBg.setBounds(TIER_LABEL_W + b.ordinal() * BRANCH_W, 4f, BRANCH_W - 8f, height - 8f);
            colBg.setTouchable(Touchable.disabled);
            tree.addActor(colBg);
        }

        // Tier row dividers and labels (T1 .. T4)
        for (int tier = 1; tier <= 4; tier++) {
            float rowBottom = height - (tier * TIER_H);
            if (tier < 4) {
                Image divider = new Image(skin.newDrawable("white", new Color(1f, 1f, 1f, 0.08f)));
                divider.setBounds(0f, rowBottom, width - 8f, 1f);
                divider.setTouchable(Touchable.disabled);
                tree.addActor(divider);
            }
            Label tierLbl = new Label("T" + tier + "\nC" + tier, skin);
            tierLbl.setFontScale(0.65f);
            tierLbl.setAlignment(Align.center);
            tierLbl.setColor(Color.LIGHT_GRAY);
            tierLbl.setBounds(0f, rowBottom, TIER_LABEL_W - 4f, TIER_H);
            tierLbl.setTouchable(Touchable.disabled);
            tree.addActor(tierLbl);
        }

        tree.addActor(edgeLayer);
        tree.addActor(nodeLayer);

        // Build directed edges with arrowheads & requirement level badges
        for (Tech t : Tech.values()) {
            for (Tech.Requirement r : t.requirements()) {
                float x1 = nodeX(r.tech) + NODE_W / 2f;
                float y1 = nodeY(r.tech, height);
                float x2 = nodeX(t) + NODE_W / 2f;
                float y2 = nodeY(t, height) + NODE_H;
                addEdge(r.tech, t, r.level, x1, y1, x2, y2);
            }
        }

        // Build tech cards
        for (final Tech t : Tech.values()) {
            float nx = nodeX(t);
            float ny = nodeY(t, height);

            Image border = new Image(skin.newDrawable("white", Color.WHITE));
            border.setBounds(nx - 3f, ny - 3f, NODE_W + 6f, NODE_H + 6f);
            border.setVisible(false);
            border.setTouchable(Touchable.disabled);
            borders.put(t, border);
            nodeLayer.addActor(border);

            final Table node = new Table(skin);
            node.setSize(NODE_W, NODE_H);
            node.setPosition(nx, ny);
            node.pad(4f, 6f, 4f, 6f);

            Table topRow = new Table();
            Label title = new Label(t.title, skin);
            title.setFontScale(0.62f);
            title.setWrap(true);
            Label cBadge = new Label("C" + t.castleLevel, skin);
            cBadge.setFontScale(0.58f);
            castleBadges.put(t, cBadge);
            topRow.add(title).width(NODE_W - 36f).left();
            topRow.add(cBadge).right().top();

            Label effLbl = new Label(shortEffect(t), skin);
            effLbl.setFontScale(0.55f);
            effLbl.setColor(new Color(0.95f, 0.95f, 0.98f, 0.85f));

            Label pip = new Label("", skin);
            pip.setFontScale(0.62f);
            pips.put(t, pip);

            node.add(topRow).growX().row();
            node.add(effLbl).left().padTop(2f).row();
            node.add(pip).left().padTop(2f);

            node.setTouchable(Touchable.enabled);
            node.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    selected = t;
                    refresh();
                }
            });

            nodeLayer.addActor(node);
            nodes.put(t, node);
        }
    }

    private void addEdge(Tech from, Tech to, int reqLevel, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));

        Image bar = new Image(skin.newDrawable("white", EDGE_DIM));
        bar.setSize(len, 2f);
        bar.setOrigin(0f, 1f);
        bar.setPosition(x1, y1);
        bar.setRotation(angleDeg);
        bar.setTouchable(Touchable.disabled);

        // Simple 2-wing arrowhead pointing into (x2, y2)
        Image arrowL = new Image(skin.newDrawable("white", EDGE_DIM));
        arrowL.setSize(10f, 2.5f);
        arrowL.setOrigin(0f, 1.25f);
        arrowL.setPosition(x2, y2);
        arrowL.setRotation(angleDeg + 150f);
        arrowL.setTouchable(Touchable.disabled);

        Image arrowR = new Image(skin.newDrawable("white", EDGE_DIM));
        arrowR.setSize(10f, 2.5f);
        arrowR.setOrigin(0f, 1.25f);
        arrowR.setPosition(x2, y2);
        arrowR.setRotation(angleDeg - 150f);
        arrowR.setTouchable(Touchable.disabled);

        Label badge = new Label("Lv." + reqLevel, skin);
        badge.setFontScale(0.55f);
        badge.pack();
        badge.setPosition((x1 + x2) / 2f - badge.getWidth() / 2f, (y1 + y2) / 2f - badge.getHeight() / 2f);
        badge.setVisible(false);
        badge.setTouchable(Touchable.disabled);

        edgeLayer.addActor(bar);
        edgeLayer.addActor(arrowL);
        edgeLayer.addActor(arrowR);
        edgeLayer.addActor(badge);

        edges.add(new Edge(from, to, reqLevel, bar, arrowL, arrowR, badge));
    }

    // ------------------------------------------------------------------ refresh
    @Override
    public void act(float delta) {
        super.act(delta);
        sinceRefresh += delta;
        if (sinceRefresh >= 1f) {
            sinceRefresh = 0f;
            refresh();
        }
    }

    private int have(String type) {
        return kingdom == null ? 0 : kingdom.getTotalResources(type);
    }

    private int castleLevel() {
        return (kingdom == null || kingdom.getCastle() == null) ? 0 : kingdom.getCastle().getLevel();
    }

    private void refresh() {
        if (kingdom == null) return;
        resources.setText("Wood " + have("Wood") + "   Stone " + have("Stone")
            + "   Coin " + have("COIN") + "   Food " + have("Food")
            + "   |   Castle Lv." + castleLevel());
        ResearchState state = kingdom.getResearch();

        // Find direct prerequisites and unlocks of the selected tech
        Set<Tech> reqTechs = new HashSet<>();
        for (Tech.Requirement r : selected.requirements()) reqTechs.add(r.tech);
        Set<Tech> unlockTechs = new HashSet<>();
        for (Tech.Requirement u : unlocksOf(selected)) unlockTechs.add(u.tech);

        // Update cards and relationship borders
        int cLvl = castleLevel();
        for (Tech t : Tech.values()) {
            int level = Research.level(kingdom, t);
            int queued = Research.queuedLevels(kingdom, t);
            StringBuilder p = new StringBuilder();
            for (int i = 1; i <= t.maxLevel; i++) {
                p.append(i <= level ? "[#]" : (i <= level + queued ? "[~]" : "[ ]"));
            }
            p.append(" ").append(level).append('/').append(t.maxLevel);
            pips.get(t).setText(p.toString());

            Label cBadge = castleBadges.get(t);
            cBadge.setColor(cLvl >= t.castleLevel ? Color.GREEN : Color.SALMON);

            Color c;
            if (level >= t.maxLevel) c = MAXED;
            else if (queued > 0 && Research.nextLevel(kingdom, t) > t.maxLevel) c = QUEUED;
            else {
                Result r = Research.check(kingdom, t);
                if (r.isSuccess()) c = AVAILABLE;
                else if (r.getMessage().startsWith("Not enough") || r.getMessage().startsWith("The research queue")) c = POOR;
                else c = LOCKED;
                if (queued > 0 && !r.isSuccess() && c == LOCKED) c = QUEUED;
            }
            nodes.get(t).setBackground(skin.newDrawable("white", c));

            Image border = borders.get(t);
            if (t == selected) {
                border.setDrawable(skin.newDrawable("white", Color.WHITE));
                border.setVisible(true);
            } else if (reqTechs.contains(t)) {
                boolean met = true;
                for (Tech.Requirement r : selected.requirements()) {
                    if (r.tech == t && Research.level(kingdom, t) < r.level) met = false;
                }
                border.setDrawable(skin.newDrawable("white", met ? EDGE_REQ_MET : EDGE_REQ_MISS));
                border.setVisible(true);
            } else if (unlockTechs.contains(t)) {
                border.setDrawable(skin.newDrawable("white", EDGE_UNLOCK));
                border.setVisible(true);
            } else {
                border.setVisible(false);
            }
        }

        // Update edges (highlight selected prerequisites & unlocks, dim everything else)
        for (Edge e : edges) {
            boolean met = Research.level(kingdom, e.from) >= e.requiredLevel;
            boolean isReq = (e.to == selected);
            boolean isUnlock = (e.from == selected);

            Color col;
            float thickness;
            boolean showBadge;
            if (isReq) {
                col = met ? EDGE_REQ_MET : EDGE_REQ_MISS;
                thickness = 3.5f;
                showBadge = true;
            } else if (isUnlock) {
                col = EDGE_UNLOCK;
                thickness = 3.5f;
                showBadge = true;
            } else {
                col = met ? EDGE_MET_DIM : EDGE_DIM;
                thickness = 1.8f;
                showBadge = false;
            }

            e.bar.setDrawable(skin.newDrawable("white", col));
            e.bar.setHeight(thickness);
            e.bar.setOrigin(0f, thickness / 2f);

            e.arrowL.setDrawable(skin.newDrawable("white", col));
            e.arrowR.setDrawable(skin.newDrawable("white", col));

            e.badge.setColor(col);
            e.badge.setVisible(showBadge);

            if (isReq || isUnlock) {
                e.bar.toFront();
                e.arrowL.toFront();
                e.arrowR.toFront();
                e.badge.toFront();
            }
        }

        buildDetail();
        buildQueue(state);
        buildSummary();
    }

    private void buildDetail() {
        detail.clearChildren();
        final Tech t = selected;
        int level = Research.level(kingdom, t);
        int next = Research.nextLevel(kingdom, t);

        Label name = new Label(t.title, skin);
        name.setColor(branchColor(t.branch));
        detail.add(name).left().row();

        Label branch = new Label(t.branch.label + "  -  Tier " + t.tier, skin);
        branch.setFontScale(0.65f);
        branch.setColor(Color.LIGHT_GRAY);
        detail.add(branch).left().row();

        Label desc = new Label(t.description, skin);
        desc.setFontScale(0.68f);
        desc.setWrap(true);
        detail.add(desc).width(340f).left().padTop(4f).row();

        String nextPreview = (level < t.maxLevel)
            ? "  ->  Next: +" + ((level + 1) * t.perLevelPercent) + "%"
            : "  (MAX)";
        Label eff = new Label(t.effectText() + "\nLevel " + level + "/" + t.maxLevel
            + "  (Now: +" + (level * t.perLevelPercent) + "%" + nextPreview + ")", skin);
        eff.setFontScale(0.68f);
        eff.setColor(Color.GOLD);
        detail.add(eff).left().padTop(4f).row();

        // Prerequisites section (Castle + Techs, clickable)
        Label reqHead = new Label("Requires:", skin);
        reqHead.setFontScale(0.7f);
        reqHead.setColor(Color.LIGHT_GRAY);
        detail.add(reqHead).left().padTop(6f).row();

        boolean castleOk = castleLevel() >= t.castleLevel;
        Label castleReq = new Label((castleOk ? "[x] " : "[ ] ") + "Castle level " + t.castleLevel
            + " (yours: " + castleLevel() + ")", skin);
        castleReq.setFontScale(0.64f);
        castleReq.setColor(castleOk ? Color.GREEN : Color.SALMON);
        detail.add(castleReq).left().row();

        for (final Tech.Requirement r : t.requirements()) {
            boolean ok = Research.level(kingdom, r.tech) >= r.level;
            Label l = new Label((ok ? "[x] " : "[ ] ") + r.tech.title + " Lv." + r.level + "  (click to view)", skin);
            l.setFontScale(0.64f);
            l.setColor(ok ? Color.GREEN : Color.SALMON);
            l.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    selected = r.tech;
                    refresh();
                }
            });
            detail.add(l).left().row();
        }

        // Unlocks section (پس‌نیازها, clickable)
        List<Tech.Requirement> unlocks = unlocksOf(t);
        if (!unlocks.isEmpty()) {
            Label unlHead = new Label("Unlocks:", skin);
            unlHead.setFontScale(0.7f);
            unlHead.setColor(EDGE_UNLOCK);
            detail.add(unlHead).left().padTop(6f).row();
            for (final Tech.Requirement u : unlocks) {
                boolean ready = Research.level(kingdom, t) >= u.level;
                Label l = new Label("-> " + u.tech.title + " (at Lv." + u.level + ")"
                    + (ready ? " [unlocked]" : ""), skin);
                l.setFontScale(0.64f);
                l.setColor(ready ? Color.GREEN : EDGE_UNLOCK);
                l.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        selected = u.tech;
                        refresh();
                    }
                });
                detail.add(l).left().row();
            }
        }

        // Cost, Time & Action Button
        if (next <= t.maxLevel) {
            int[] cost = Research.cost(t, next);
            String[] names = {"Wood", "Stone", "Coin", "Food"};
            String[] keys = {"Wood", "Stone", "COIN", "Food"};
            Label head = new Label("Level " + next + " costs:", skin);
            head.setFontScale(0.7f);
            detail.add(head).left().padTop(6f).row();
            for (int i = 0; i < 4; i++) {
                if (cost[i] <= 0) continue;
                boolean ok = have(keys[i]) >= cost[i];
                Label l = new Label(names[i] + " " + cost[i] + "  (you have " + have(keys[i]) + ")", skin);
                l.setFontScale(0.64f);
                l.setColor(ok ? Color.GREEN : Color.SALMON);
                detail.add(l).left().row();
            }
            int speed = 1;
            if (kingdom.getOwner() != null && kingdom.getOwner().getGame() != null) {
                speed = kingdom.getOwner().getGame().getSpeed();
            }
            Label time = new Label("Time: " + Research.durationText(Research.durationMillis(kingdom, t, next, speed))
                + (Research.bonusPercent(kingdom, Effect.RESEARCH_SPEED) > 0
                ? "  (speed +" + Research.bonusPercent(kingdom, Effect.RESEARCH_SPEED) + "%)" : ""), skin);
            time.setFontScale(0.64f);
            detail.add(time).left().padTop(2f).row();

            final Result check = Research.check(kingdom, t);
            TextButton go = new TextButton("Research level " + next, skin);
            go.setDisabled(!check.isSuccess());
            go.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, Actor actor) {
                    if (!check.isSuccess()) {
                        say(check.getMessage(), false);
                        return;
                    }
                    Result r = mediator.researchStart(t);
                    say(r.getMessage(), r.isSuccess());
                    refresh();
                }
            });
            detail.add(go).width(260f).height(38f).left().padTop(8f).row();
            if (!check.isSuccess()) {
                Label why = new Label(check.getMessage(), skin);
                why.setFontScale(0.63f);
                why.setWrap(true);
                why.setColor(Color.SALMON);
                detail.add(why).width(340f).left().padTop(2f).row();
            }
        } else {
            Label done = new Label("Fully researched.", skin);
            done.setColor(Color.GOLD);
            detail.add(done).left().padTop(8f).row();
        }
    }

    private void buildQueue(ResearchState state) {
        queueBox.clearChildren();
        Label head = new Label("Research queue (" + state.queue().size() + "/" + Research.MAX_QUEUE + ")", skin);
        head.setFontScale(0.75f);
        queueBox.add(head).left().colspan(4).row();
        List<ResearchState.Task> queue = state.queue();
        if (queue.isEmpty()) {
            Label none = new Label("Nothing is being researched.", skin);
            none.setFontScale(0.65f);
            none.setColor(Color.GRAY);
            queueBox.add(none).left().colspan(4).row();
            return;
        }
        ProgressBar.ProgressBarStyle barStyle = skin.get("default-horizontal", ProgressBar.ProgressBarStyle.class);
        for (int i = 0; i < queue.size(); i++) {
            final int index = i;
            ResearchState.Task task = queue.get(i);
            Tech t = Tech.valueOf(task.techId);
            Label l = new Label((i == 0 ? "NOW  " : "#" + (i + 1) + "  ") + t.title + " Lv." + task.level, skin);
            l.setFontScale(0.68f);
            l.setColor(i == 0 ? Color.GOLD : Color.WHITE);
            queueBox.add(l).left().width(230f);

            ProgressBar bar = new ProgressBar(0, Math.max(1, task.requiredMillis), 1, false, barStyle);
            long remaining = Research.remainingMillis(task);
            bar.setValue(task.started() ? task.requiredMillis - remaining : 0);
            queueBox.add(bar).width(240f).height(12f).padLeft(6f);

            Label eta = new Label(task.started() ? Research.durationText(remaining) : "waiting", skin);
            eta.setFontScale(0.65f);
            queueBox.add(eta).width(75f).padLeft(6f);

            TextButton cancel = new TextButton("Cancel", skin);
            cancel.addListener(new ChangeListener() {
                @Override
                public void changed(ChangeEvent event, Actor actor) {
                    Result r = mediator.researchCancel(index);
                    say(r.getMessage(), r.isSuccess());
                    refresh();
                }
            });
            queueBox.add(cancel).width(80f).height(26f).padLeft(6f).row();
        }
    }

    private void buildSummary() {
        summaryBox.clearChildren();
        Label head = new Label("Your active bonuses", skin);
        head.setFontScale(0.75f);
        head.setColor(Color.GOLD);
        summaryBox.add(head).left().row();
        boolean any = false;
        for (Effect e : Effect.values()) {
            int pct = Research.bonusPercent(kingdom, e);
            if (pct <= 0) continue;
            any = true;
            Label l = new Label("+" + pct + "%  " + e.label, skin);
            l.setFontScale(0.64f);
            l.setColor(Color.GREEN);
            summaryBox.add(l).left().row();
        }
        if (!any) {
            Label none = new Label(Research.enabled()
                ? "No technology learned yet."
                : "Research is off: no bonuses apply.", skin);
            none.setFontScale(0.64f);
            none.setColor(Color.GRAY);
            summaryBox.add(none).left().row();
        }
        Label total = new Label("Levels completed: " + kingdom.getResearch().completedLevels(), skin);
        total.setFontScale(0.64f);
        summaryBox.add(total).left().padTop(4f).row();
    }

    private void say(String msg, boolean ok) {
        status.setText(msg);
        status.setColor(ok ? Color.GREEN : Color.SALMON);
    }
}
