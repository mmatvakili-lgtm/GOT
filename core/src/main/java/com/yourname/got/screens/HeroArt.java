package com.yourname.got.screens;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

import java.util.HashMap;
import java.util.Map;

/**
 * Cached, crash-safe loader for hero portraits and the White Walker assault banner.
 * Returns null if an image file is missing so every UI panel falls back gracefully.
 */
public final class HeroArt {
    private static final Map<String, Drawable> CACHE = new HashMap<>();

    private HeroArt() {}

    public static Drawable forHeroName(String heroName) {
        if (heroName == null) return null;
        String lower = heroName.trim().toLowerCase();
        if (lower.contains("wolf") || lower.contains("dire")) return load("images/heroes/hero_winterfell.jpg");
        if (lower.contains("knight")) return load("images/heroes/hero_eyrie.jpg");
        if (lower.contains("reaver") || lower.contains("iron")) return load("images/heroes/hero_iron_islands.jpg");
        if (lower.contains("lion")) return load("images/heroes/hero_casterly_rock.jpg");
        if (lower.contains("theurgist")) return load("images/heroes/hero_storms_end.jpg");
        if (lower.contains("warden") || lower.contains("green")) return load("images/heroes/hero_highgarden.jpg");
        if (lower.contains("dragon")) return load("images/heroes/hero_dragonstone.jpg");
        return null;
    }

    public static Drawable forKingdom(String kingdomName) {
        if (kingdomName == null) return null;
        switch (kingdomName.trim().toUpperCase()) {
            case "WINTERFELL": return load("images/heroes/hero_winterfell.jpg");
            case "EYRIE": return load("images/heroes/hero_eyrie.jpg");
            case "IRON_ISLANDS": return load("images/heroes/hero_iron_islands.jpg");
            case "CASTERLY_ROCK": return load("images/heroes/hero_casterly_rock.jpg");
            case "STORMS_END": return load("images/heroes/hero_storms_end.jpg");
            case "HIGHGARDEN": return load("images/heroes/hero_highgarden.jpg");
            case "DRAGONSTONE": return load("images/heroes/hero_dragonstone.jpg");
            default: return null;
        }
    }

    public static Drawable whiteWalkerBanner() {
        return load("images/heroes/ww_assault_banner.jpg");
    }

    private static Drawable load(String path) {
        if (CACHE.containsKey(path)) return CACHE.get(path);
        try {
            if (!Gdx.files.internal(path).exists()) {
                CACHE.put(path, null);
                return null;
            }
            Texture t = new Texture(Gdx.files.internal(path));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            Drawable d = new TextureRegionDrawable(new TextureRegion(t));
            CACHE.put(path, d);
            return d;
        } catch (RuntimeException e) {
            CACHE.put(path, null);
            return null;
        }
    }
}
