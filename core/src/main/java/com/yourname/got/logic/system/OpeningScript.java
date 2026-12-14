package com.yourname.got.logic.system;

import java.util.ArrayList;
import java.util.List;

/**
 * Tailored 4-scene opening prologue for each of the seven kingdoms.
 * Uses pure cinematic artwork and optional Gemini voiceovers (intro_1 .. intro_4).
 */
public final class OpeningScript {
    private OpeningScript() {}

    public static final class Scene {
        public final String title;
        public final String subtitle;
        public final String text;
        public final float seconds;
        public final EndingScript.Mood mood;
        public final String mediaKey;
        public final String voiceKey;
        public final boolean showHeroPortrait;

        public Scene(String title, String subtitle, String text, float seconds,
                     EndingScript.Mood mood, String mediaKey, String voiceKey, boolean showHeroPortrait) {
            this.title = title;
            this.subtitle = subtitle;
            this.text = text;
            this.seconds = seconds;
            this.mood = mood;
            this.mediaKey = mediaKey;
            this.voiceKey = voiceKey;
            this.showHeroPortrait = showHeroPortrait;
        }
    }

    private static final class Lore {
        final String mediaKey, house, seat, motto, realmLine, threatLine;
        final EndingScript.Mood homeMood;

        Lore(String mediaKey, String house, String seat, String motto,
             String realmLine, String threatLine, EndingScript.Mood homeMood) {
            this.mediaKey = mediaKey;
            this.house = house;
            this.seat = seat;
            this.motto = motto;
            this.realmLine = realmLine;
            this.threatLine = threatLine;
            this.homeMood = homeMood;
        }
    }

    private static Lore loreFor(String kingdom) {
        String k = kingdom == null ? "" : kingdom.trim().toUpperCase();
        switch (k) {
            case "WINTERFELL":
                return new Lore("kingdom_winterfell", "House Stark", "Winterfell", "Winter Is Coming",
                    "Beneath ancient snow-laden walls, the North watches in silence while direwolves prowl the frost.",
                    "Beyond the Wall, the dead gather beneath a freezing moon. Prepare your walls before winter claims all.",
                    EndingScript.Mood.STORM);
            case "EYRIE":
                return new Lore("kingdom_eyrie", "House Arryn", "the Eyrie", "As High as Honor",
                    "High above a sea of clouds, the pale towers of the Eyrie stand untouchable over the Vale.",
                    "Rival banners march in the valleys below while winter storms climb the mountain passes.",
                    EndingScript.Mood.DAWN);
            case "IRON_ISLANDS":
                return new Lore("kingdom_iron_islands", "House Greyjoy", "Pyke", "We Do Not Sow",
                    "Black longships ride crashing waves beneath the storm-lashed stone towers of Pyke.",
                    "What is taken by iron is kept by blood. Rival fleets and an endless winter circle your shores.",
                    EndingScript.Mood.STORM);
            case "CASTERLY_ROCK":
                return new Lore("kingdom_casterly_rock", "House Lannister", "Casterly Rock", "Hear Me Roar",
                    "Carved into golden cliffs above the sunset sea, the vaults of Casterly Rock echo with ambition.",
                    "Gold buys steel and armies, yet rival lords and the coming Long Night test every crown.",
                    EndingScript.Mood.GOLD);
            case "STORMS_END":
                return new Lore("kingdom_storms_end", "House Baratheon", "Storm's End", "Ours Is the Fury",
                    "Tempests and lightning break endlessly against the ancient curved walls of Storm's End.",
                    "Answer every siege with iron resolve. Neither rival armies nor the freezing tide will find you yielding.",
                    EndingScript.Mood.STORM);
            case "HIGHGARDEN":
                return new Lore("kingdom_highgarden", "House Tyrell", "Highgarden", "Growing Strong",
                    "Sunlit rose terraces and golden fields stretch across the Reach beneath the spires of Highgarden.",
                    "Even the richest harvest faces iron and frost. Turn abundance into steel before the storm arrives.",
                    EndingScript.Mood.DAWN);
            case "DRAGONSTONE":
                return new Lore("kingdom_dragonstone", "House Targaryen", "Dragonstone", "Fire and Blood",
                    "Forged from black volcanic stone above boiling dark seas, Dragonstone smolders with ancient fire.",
                    "Dragons circle the ash-filled sky. When the Long Night descends, fire and obsidian must answer.",
                    EndingScript.Mood.FIRE);
            default:
                return new Lore("dawn_rise", "The Realm", "your Keep", "The Night Is Dark",
                    "Across Westeros, seven banners rise over stone keeps, rich mines, and contested roads.",
                    "Build your economy, train your legions, and brace for both rival lords and the Long Night.",
                    EndingScript.Mood.STORM);
        }
    }

    public static List<Scene> build(String kingdom, String playerName, String gameName) {
        Lore l = loreFor(kingdom);
        String ruler = (playerName == null || playerName.isBlank()) ? "Commander" : playerName;
        String campaign = (gameName == null || gameName.isBlank()) ? "Westeros" : gameName;

        List<Scene> list = new ArrayList<>();
        list.add(new Scene(
            "WESTEROS AT WAR",
            "Campaign: " + campaign,
            "Crowns are forged in steel and ambition. " + l.realmLine,
            6.5f, l.homeMood, l.mediaKey, "intro_1", false
        ));
        list.add(new Scene(
            l.house.toUpperCase(),
            "Seat of Power: " + l.seat,
            ruler + " takes command at " + l.seat + ". Raise mines, fortify your walls, and awaken your house hero.",
            7.0f, EndingScript.Mood.GOLD, l.mediaKey, "intro_2", true
        ));
        list.add(new Scene(
            "RIVALS AND THE LONG NIGHT",
            "Steel Against Frost",
            l.threatLine,
            7.0f, EndingScript.Mood.NIGHT, "army_of_dead", "intro_3", false
        ));
        list.add(new Scene(
            "\"" + l.motto.toUpperCase() + "\"",
            "Your Rule Begins",
            "Every mine, every soldier, and every battle shapes the fate of the realm, " + ruler + ".",
            5.5f, EndingScript.Mood.FIRE, "battle_clash", "intro_4", false
        ));
        return list;
    }
}
