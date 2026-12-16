package com.yourname.got.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener.ChangeEvent;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextTooltip;
import com.badlogic.gdx.scenes.scene2d.ui.TooltipManager;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.util.UserSettings;

/**
 * One place for the look of the game: the colour palette, extra button and label styles, and the small window fade-in.
 * Every screen loads its skin through {@link #loadSkin()}. The extra styles are only added on top of the existing skin
 * (nothing is replaced), and if adding them ever fails the plain skin is used, so the theme can never stop the game.
 */
public final class UiTheme {
    private UiTheme() {}

    // palette
    public static final Color GOLD = new Color(0.95f, 0.78f, 0.30f, 1f);
    public static final Color GOOD = new Color(0.45f, 0.85f, 0.55f, 1f);
    public static final Color BAD = new Color(1.00f, 0.45f, 0.40f, 1f);
    public static final Color WARN = new Color(1.00f, 0.72f, 0.28f, 1f);
    public static final Color MUTED = new Color(0.66f, 0.69f, 0.76f, 1f);
    public static final Color PANEL = new Color(0.12f, 0.13f, 0.17f, 0.96f);

    private static final float FADE_SECONDS = 0.15f;

    /** Loads the shared skin and adds the themed styles: buttons "primary", "danger", "gold"; labels "good", "bad", "warn", "muted", "heading". */
    public static Skin loadSkin() {
        Skin skin = new Skin(Gdx.files.internal("ui/plain-james-ui.json"));
        try {
            decorate(skin);
        } catch (RuntimeException e) {
            GameLog.error("UI theme could not be applied, using the plain skin: " + e);
        }
        return skin;
    }

    /**
     * The skin for the in-game screen: same as {@link #loadSkin()}, but its windows and dialogs are dark with a gold
     * title. Labels in the game are white by default, so on the skin's pale window frame they were unreadable
     * (Train Soldiers, Attack, Briefing, Mailbox ...); a dark frame makes all of them readable at once.
     */
    public static Skin loadGameSkin() {
        Skin skin = loadSkin();
        try {
            for (String name : new String[] {"default", "dialog"}) {
                if (!skin.has(name, com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle.class)) continue;
                com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle w =
                    skin.get(name, com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle.class);
                if (w.background != null) {
                    // newDrawable resolves atlas regions (and nine-patches) too, so the frame keeps its border and padding
                    w.background = skin.newDrawable("window", new Color(0.16f, 0.17f, 0.22f, 1f));
                }
                w.titleFontColor = GOLD;
            }
        } catch (RuntimeException e) {
            GameLog.error("Dark windows could not be applied, keeping the plain ones: " + e);
        }
        return skin;
    }

    /** A progress bar with a dark track and a coloured fill (the skin's own bar is plain white). */
    public static com.badlogic.gdx.scenes.scene2d.ui.ProgressBar.ProgressBarStyle progressStyle(Skin skin, Color fill, float height) {
        com.badlogic.gdx.scenes.scene2d.ui.ProgressBar.ProgressBarStyle st = new com.badlogic.gdx.scenes.scene2d.ui.ProgressBar.ProgressBarStyle();
        Drawable track = skin.newDrawable("white", new Color(0.10f, 0.11f, 0.16f, 1f));
        track.setMinHeight(height);
        track.setMinWidth(0f);
        Drawable bar = skin.newDrawable("white", fill);
        bar.setMinHeight(height);
        bar.setMinWidth(0f);
        st.background = track;
        st.knobBefore = bar;
        return st;
    }

    /** A button in one of the themed styles (primary, danger, gold, slate); without the theme it is the plain skin button with readable dark text. */
    public static TextButton styled(Skin skin, String text, String style) {
        if (skin.has(style, TextButton.TextButtonStyle.class)) return new TextButton(text, skin, style);
        TextButton b = new TextButton(text, skin);
        b.getLabel().setColor(Color.BLACK);
        return b;
    }

    /** A dark rounded card for a form in the middle of a screen. Labels in it are white; without the theme it is a plain table. */
    public static com.badlogic.gdx.scenes.scene2d.ui.Table card(Skin skin) {
        com.badlogic.gdx.scenes.scene2d.ui.Table t = new com.badlogic.gdx.scenes.scene2d.ui.Table(skin);
        try {
            if (skin.has("round-white", Drawable.class)) {
                t.setBackground(skin.newDrawable("round-white", new Color(0.13f, 0.08f, 0.05f, 0.78f))); // warm and see-through: matches the fire of the artwork, does not hide it
            }
        } catch (RuntimeException ignored) { /* plain table */ }
        t.pad(28f, 34f, 28f, 34f);
        return t;
    }

    /** A password field with a small Show/Hide button beside it, so a typed password can be checked. */
    public static com.badlogic.gdx.scenes.scene2d.ui.Table passwordRow(Skin skin, final com.badlogic.gdx.scenes.scene2d.ui.TextField field, float fieldWidth) {
        final TextButton toggle = styled(skin, "Show", "slate");
        toggle.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ChangeListener() {
            @Override public void changed(ChangeEvent event, Actor actor) {
                boolean hidden = field.isPasswordMode();
                field.setPasswordMode(!hidden);
                toggle.setText(hidden ? "Hide" : "Show");
            }
        });
        com.badlogic.gdx.scenes.scene2d.ui.Table row = new com.badlogic.gdx.scenes.scene2d.ui.Table();
        row.add(field).width(fieldWidth);
        row.add(toggle).width(70f).height(Math.max(34f, field.getPrefHeight())).padLeft(6f);
        return row;
    }

    private static void decorate(Skin skin) {
        if (!skin.has("round-white", Drawable.class)) return;
        TextButton.TextButtonStyle base = skin.get("default", TextButton.TextButtonStyle.class);
        skin.add("primary", button(skin, base, new Color(0.16f, 0.55f, 0.28f, 1f), new Color(0.22f, 0.70f, 0.36f, 1f),
            new Color(0.10f, 0.40f, 0.20f, 1f), Color.WHITE), TextButton.TextButtonStyle.class);
        skin.add("danger", button(skin, base, new Color(0.62f, 0.16f, 0.16f, 1f), new Color(0.78f, 0.22f, 0.22f, 1f),
            new Color(0.45f, 0.10f, 0.10f, 1f), Color.WHITE), TextButton.TextButtonStyle.class);
        skin.add("gold", button(skin, base, new Color(0.75f, 0.58f, 0.16f, 1f), new Color(0.92f, 0.74f, 0.27f, 1f),
            new Color(0.55f, 0.42f, 0.10f, 1f), new Color(0.10f, 0.08f, 0.02f, 1f)), TextButton.TextButtonStyle.class);

        skin.add("slate", button(skin, base, new Color(0.24f, 0.27f, 0.35f, 1f), new Color(0.33f, 0.37f, 0.48f, 1f),
            new Color(0.16f, 0.18f, 0.25f, 1f), Color.WHITE), TextButton.TextButtonStyle.class);

        Label.LabelStyle label = skin.get("default", Label.LabelStyle.class);
        addLabel(skin, label, "good", GOOD);
        addLabel(skin, label, "bad", BAD);
        addLabel(skin, label, "warn", WARN);
        addLabel(skin, label, "muted", MUTED);
        addLabel(skin, label, "heading", GOLD);

        // The skin's own tooltip is white text on a white box, so a readable one is added next to it.
        TextTooltip.TextTooltipStyle tip = new TextTooltip.TextTooltipStyle();
        tip.label = new Label.LabelStyle(label);
        tip.label.fontColor = Color.WHITE;
        tip.background = skin.newDrawable("round-white", new Color(0.08f, 0.09f, 0.13f, 0.95f));
        skin.add("themed", tip, TextTooltip.TextTooltipStyle.class);
        TooltipManager.getInstance().initialTime = 0.35f;
    }

    private static TextButton.TextButtonStyle button(Skin skin, TextButton.TextButtonStyle base, Color up, Color over, Color down, Color font) {
        TextButton.TextButtonStyle s = new TextButton.TextButtonStyle(base);
        s.up = skin.newDrawable("round-white", up);
        s.over = skin.newDrawable("round-white", over);
        s.down = skin.newDrawable("round-white", down);
        s.fontColor = font;
        return s;
    }

    private static void addLabel(Skin skin, Label.LabelStyle base, String name, Color color) {
        Label.LabelStyle s = new Label.LabelStyle(base);
        s.fontColor = color;
        skin.add(name, s, Label.LabelStyle.class);
    }

    /** Dark background for a whole panel, so light text is readable inside the skin's pale windows. Never throws. */
    public static void darkBackground(Skin skin, com.badlogic.gdx.scenes.scene2d.ui.Table table) {
        try {
            table.setBackground(skin.newDrawable("white", PANEL));
        } catch (RuntimeException ignored) { }
    }

    /** A readable tooltip for an actor, or null when the theme is not available or there is no text. */
    public static TextTooltip tooltip(Skin skin, String text) {
        if (text == null || text.isEmpty() || !skin.has("themed", TextTooltip.TextTooltipStyle.class)) return null;
        return new TextTooltip(text, skin, "themed");
    }

    /** One-line help for the right-hand menu buttons, by button text (null for unknown buttons). */
    public static String menuTip(String button) {
        if (button == null) return null;
        switch (button) {
            case "New Building": return "Build a mine, storage, camp, barrack or tower";
            case "Overhaul": return "Upgrade or repair a building";
            case "Destroy": return "Remove a building";
            case "Move": return "Move a building to another tile";
            case "Train Soldiers": return "Train infantry, archers and cavalry";
            case "Attack": return "Send an army against another kingdom";
            case "History": return "Past battles and their replays";
            case "Shipping": return "Port, ships and sea travel";
            case "Kingdom": return "Your kingdom's defences and army";
            case "WhiteWalkers": return "Information about the White Walker threat";
            case "Buy": return "Trade with the market";
            case "Sell": return "Sell to the market";
            case "Help": return "Help defend the Wall";
            default: return null;
        }
    }

    /** Colour of a line in the message log by type (ERROR, SYSTEM, NOTIF); other types are white. */
    public static Color messageColor(String type) {
        if ("ERROR".equals(type)) return BAD;
        if ("SYSTEM".equals(type)) return GOOD;
        if ("NOTIF".equals(type)) return WARN;
        return Color.WHITE;
    }

    /** A short fade-in for a freshly opened window. Does nothing when visual effects are off in Settings. */
    public static void fadeIn(Actor actor) {
        if (actor == null || !UserSettings.isEffectsEnabled()) return;
        actor.getColor().a = 0f;
        actor.addAction(Actions.fadeIn(FADE_SECONDS));
    }
}
