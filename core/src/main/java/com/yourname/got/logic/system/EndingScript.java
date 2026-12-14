package com.yourname.got.logic.system;

import com.yourname.got.logic.login.PlayerResult;
import com.yourname.got.logic.model.GameRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * The story told at the end of a game: a directed multi-scene script for every combination
 * of ending and kingdom, linking each shot to its cinematic visual/clip and optional voiceover.
 * Pure data and timing, no graphics, so EndingScriptTest runs headlessly.
 */
public final class EndingScript {
    private EndingScript() {}

    public enum Kind {
        DAWN("THE DAWN"),
        FALLEN("THE FALLEN"),
        ETERNAL_NIGHT("THE ETERNAL NIGHT"),
        THRONE("THE IRON THRONE"),
        CONQUERED("THE CONQUERED");

        public final String headline;

        Kind(String headline) {
            this.headline = headline;
        }
    }

    public enum Mood { NIGHT, STORM, FIRE, ASH, DAWN, GOLD }

    public static final class Shot {
        public final String title, text;
        public final float seconds;
        public final Mood mood;
        public final String mediaKey;
        public final String voiceKey;

        Shot(String title, String text, float seconds, Mood mood) {
            this(title, text, seconds, mood, "", "");
        }

        Shot(String title, String text, float seconds, Mood mood, String mediaKey, String voiceKey) {
            this.title = title;
            this.text = text;
            this.seconds = seconds;
            this.mood = mood;
            this.mediaKey = mediaKey == null ? "" : mediaKey;
            this.voiceKey = voiceKey == null ? "" : voiceKey;
        }
    }

    private static final class House {
        final String key, name, words, ruler, seat, dawn, fall, throne;

        House(String key, String name, String words, String ruler, String seat, String dawn, String fall, String throne) {
            this.key = key;
            this.name = name;
            this.words = words;
            this.ruler = ruler;
            this.seat = seat;
            this.dawn = dawn;
            this.fall = fall;
            this.throne = throne;
        }
    }

    private static House house(String kingdom) {
        String k = kingdom == null ? "" : kingdom.toUpperCase();
        switch (k) {
            case "WINTERFELL":
                return new House("kingdom_winterfell", "Stark", "Winter Is Coming", "Warden of the North", "Winterfell",
                    "Snow melted from the walls of Winterfell, and the wolves of the North howled at a sun they had almost forgotten.",
                    "The great hall of Winterfell stood silent. Winter had come at last, and it had come for the Starks.",
                    "The wolf banner rose over the Red Keep, and the North remembered who now ruled the Seven Kingdoms.");
            case "EYRIE":
                return new House("kingdom_eyrie", "Arryn", "As High as Honor", "Lord of the Eyrie", "the Eyrie",
                    "High above the clouds the Eyrie caught the first light, and the falcons of the Vale took flight into a clear sky.",
                    "The Moon Door stood open and the wind carried the last falcons away. The Eyrie fell, and the Vale with it.",
                    "From the Eyrie to the Iron Throne the falcon banner flew, as high as honor could lift it.");
            case "IRON_ISLANDS":
                return new House("kingdom_iron_islands", "Greyjoy", "We Do Not Sow", "Lord Reaper of Pyke", "Pyke",
                    "The sea rolled grey and calm around Pyke. The ironborn had held, and the Drowned God was content.",
                    "Pyke sank beneath the black waves. What is dead may never die, but the ironborn did not rise again.",
                    "The kraken sat the Iron Throne, and the ironborn took what they had never sown.");
            case "CASTERLY_ROCK":
                return new House("kingdom_casterly_rock", "Lannister", "Hear Me Roar", "Lord of Casterly Rock", "Casterly Rock",
                    "Gold glittered on the cliffs of Casterly Rock as dawn broke. A Lannister always pays his debts, and the realm owed them much.",
                    "The lion's roar went quiet beneath the Rock. All the gold of the West could not buy back one more hour of night.",
                    "The lion took the Iron Throne, and every lord in Westeros owed him a debt.");
            case "STORMS_END":
                return new House("kingdom_storms_end", "Baratheon", "Ours Is the Fury", "Lord of Storm's End", "Storm's End",
                    "The storms that never left Storm's End finally fell silent, and the stag walked out into a clear and quiet morning.",
                    "Storm's End, which had broken every siege, was broken at last. Even fury is no answer to the dead.",
                    "The stag crowned the Iron Throne, and the fury of the Stormlands became the law of the realm.");
            case "HIGHGARDEN":
                return new House("kingdom_highgarden", "Tyrell", "Growing Strong", "Lord of Highgarden", "Highgarden",
                    "Spring came early to Highgarden. Roses pushed through the ash and the Reach bloomed over the graves of the dead.",
                    "The roses of Highgarden withered under the frost. No garden grows in the Long Night.",
                    "The rose climbed the Iron Throne, and the Reach fed a realm that remembered how to grow.");
            case "DRAGONSTONE":
                return new House("kingdom_dragonstone", "Targaryen", "Fire and Blood", "Prince of Dragonstone", "Dragonstone",
                    "Fire and dragonglass had held the dark. The dragon banner flew over Dragonstone as the first sun in a month touched the sea.",
                    "The fires of Dragonstone went out one by one. Fire and blood were not enough, and the last dragon fell silent.",
                    "The three-headed dragon claimed the Iron Throne, and the world heard fire and blood once more.");
            default:
                return new House("dawn_rise", "the realm", "The Night Is Dark", "ruler of the realm", "the keep",
                    "The sun rose over a kingdom that had refused to die.",
                    "The kingdom fell, and the snow covered what was left.",
                    "One ruler remained, and the Iron Throne was theirs.");
        }
    }

    public static Kind kindFor(GameRecord.GameResult result, PlayerResult.PlayerStatus status) {
        if (result == GameRecord.GameResult.WHITE_WALKERS_WON) return Kind.ETERNAL_NIGHT;
        if (result == GameRecord.GameResult.LAST_PLAYER_STANDING) {
            return status == PlayerResult.PlayerStatus.WINNER ? Kind.THRONE : Kind.CONQUERED;
        }
        return status == PlayerResult.PlayerStatus.DEFEATED ? Kind.FALLEN : Kind.DAWN;
    }

    public static List<Shot> build(Kind kind, String kingdom, String player, int rank, int survivors, int players) {
        House h = house(kingdom);
        String who = (player == null || player.isEmpty()) ? "the ruler" : player;
        List<Shot> s = new ArrayList<>();
        switch (kind) {
            case DAWN:
                s.add(new Shot("THE LONG NIGHT",
                    "For thirty days the sky was black, and the Army of the Dead marched beneath a freezing moon.",
                    6.5f, Mood.NIGHT, "army_of_dead", "end_dawn_1"));
                s.add(new Shot(h.seat.toUpperCase(),
                    "At " + h.seat + ", the " + h.ruler + " rallied the last living banners of House " + h.name + " behind the walls.",
                    6.5f, Mood.STORM, h.key, "end_dawn_2"));
                s.add(new Shot("THE FINAL STAND",
                    "Flaming arrows split the blizzard as steel and dragonglass clashed against the endless tide of frost.",
                    6.5f, Mood.FIRE, "battle_clash", "end_dawn_3"));
                s.add(new Shot("BLADES AT THE GATE",
                    "Champions met before the burning gate, refusing to yield a single step to the coming dark.",
                    6.5f, Mood.FIRE, "hero_duel", "end_dawn_4"));
                s.add(new Shot("THE NIGHT KING FALLS",
                    "He raised his arms one last time. The line held. His armor cracked in fire and ice, and his legion shattered to snow.",
                    7.5f, Mood.FIRE, "night_king_falls", "end_dawn_5"));
                s.add(new Shot("THE DAWN",
                    h.dawn,
                    7.5f, Mood.DAWN, "dawn_rise", "end_dawn_6"));
                s.add(new Shot("HOUSE " + h.name.toUpperCase(),
                    (survivors < players
                        ? (players - survivors) + " kingdom" + (players - survivors == 1 ? "" : "s") + " did not see this morning. "
                        : "Every kingdom saw this morning. ") + "Hail " + who + ", " + h.ruler + ".",
                    6.5f, Mood.GOLD, h.key, "end_dawn_7"));
                s.add(new Shot("\"" + h.words.toUpperCase() + "\"",
                    "The Long Night is broken, and the realm endures.",
                    5.5f, Mood.GOLD, "dawn_rise", "end_dawn_8"));
                break;

            case FALLEN:
                s.add(new Shot("THE LONG NIGHT",
                    "The dead poured out of the blizzard in numbers no mortal army could endure.",
                    6.5f, Mood.NIGHT, "army_of_dead", "end_fallen_1"));
                s.add(new Shot("SIEGE OF " + h.seat.toUpperCase(),
                    "Flames and frost consumed the battlements as the defenders fought until the last gate splintered.",
                    6.5f, Mood.FIRE, "kingdom_siege", "end_fallen_2"));
                s.add(new Shot(h.seat.toUpperCase(),
                    h.fall,
                    7.5f, Mood.ASH, h.key, "end_fallen_3"));
                s.add(new Shot("HOUSE " + h.name.toUpperCase(),
                    "The banners burned in the snow. " + who + " ranked " + rank + ordinal(rank) + " when the keep went silent.",
                    6.5f, Mood.ASH, "battle_clash", "end_fallen_4"));
                s.add(new Shot("THE DAWN, WITHOUT YOU",
                    "Others lived to see the sun break through the clouds. They will remember the sacrifice of House " + h.name + ".",
                    7.0f, Mood.DAWN, "dawn_rise", "end_fallen_5"));
                s.add(new Shot("\"" + h.words.toUpperCase() + "\"",
                    "Their words are all that remain.",
                    5.5f, Mood.ASH, h.key, "end_fallen_6"));
                break;

            case ETERNAL_NIGHT:
                s.add(new Shot("THE LONG NIGHT",
                    "No kingdom stood when the dawn should have come. The storm swallowed every horizon.",
                    6.5f, Mood.NIGHT, "army_of_dead", "end_night_1"));
                s.add(new Shot("THE LAST SIEGE",
                    "Fire died along the walls and the last living lines broke beneath the weight of the dead.",
                    6.5f, Mood.FIRE, "kingdom_siege", "end_night_2"));
                s.add(new Shot(h.seat.toUpperCase(),
                    h.fall,
                    7.0f, Mood.ASH, h.key, "end_night_3"));
                s.add(new Shot("THE NIGHT KING",
                    "He walked through the shattered gates of the last keep, and the silent legions knelt around him.",
                    7.0f, Mood.STORM, "army_of_dead", "end_night_4"));
                s.add(new Shot("THE SUN NEVER ROSE",
                    "The Seven Kingdoms, and everyone who had fought over them, became part of the endless snow.",
                    7.0f, Mood.NIGHT, "iron_throne", "end_night_5"));
                s.add(new Shot("\"" + h.words.toUpperCase() + "\"",
                    "Winter has come, and it will never leave.",
                    5.5f, Mood.ASH, h.key, "end_night_6"));
                break;

            case THRONE:
                s.add(new Shot("THE WAR OF KINGS",
                    "Across muddy plains and burning strongholds, rival armies shattered against your steel.",
                    6.5f, Mood.FIRE, "battle_clash", "end_throne_1"));
                s.add(new Shot("THE LAST RIVAL FALLS",
                    "Champions clashed before the final gate until every rival banner lay in the dust. " + who + " stood alone.",
                    6.5f, Mood.STORM, "hero_duel", "end_throne_2"));
                s.add(new Shot("MARCH FROM " + h.seat.toUpperCase(),
                    "From " + h.seat + ", the " + h.ruler + " marched at the head of victorious legions toward King's Landing.",
                    6.5f, Mood.FIRE, h.key, "end_throne_3"));
                s.add(new Shot("THE IRON THRONE",
                    h.throne,
                    7.5f, Mood.GOLD, "iron_throne", "end_throne_4"));
                s.add(new Shot("HOUSE " + h.name.toUpperCase(),
                    "Hail " + who + ", ruler of the Seven Kingdoms and protector of the realm.",
                    6.5f, Mood.GOLD, "iron_throne", "end_throne_5"));
                s.add(new Shot("\"" + h.words.toUpperCase() + "\"",
                    "The game of thrones is won.",
                    5.5f, Mood.GOLD, h.key, "end_throne_6"));
                break;

            case CONQUERED:
            default:
                s.add(new Shot("THE LAST BATTLE",
                    "One by one the great houses fell in fire and steel, until a single banner remained standing.",
                    6.5f, Mood.FIRE, "battle_clash", "end_conq_1"));
                s.add(new Shot("SIEGE OF " + h.seat.toUpperCase(),
                    "Engines of war battered the stone walls while flames lit the night sky above the keep.",
                    6.5f, Mood.STORM, "kingdom_siege", "end_conq_2"));
                s.add(new Shot(h.seat.toUpperCase(),
                    h.fall,
                    7.0f, Mood.ASH, h.key, "end_conq_3"));
                s.add(new Shot("THE IRON THRONE",
                    "Another sits the throne of swords. " + who + " ranked " + rank + ordinal(rank) + " in the game of thrones.",
                    7.0f, Mood.GOLD, "iron_throne", "end_conq_4"));
                s.add(new Shot("\"" + h.words.toUpperCase() + "\"",
                    "House " + h.name + " will be remembered.",
                    5.5f, Mood.ASH, h.key, "end_conq_5"));
                break;
        }
        return s;
    }

    public static float totalSeconds(List<Shot> shots) {
        float t = 0;
        for (Shot x : shots) t += x.seconds;
        return t;
    }

    private static String ordinal(int n) {
        int m = n % 100;
        if (m >= 11 && m <= 13) return "th";
        switch (n % 10) {
            case 1: return "st";
            case 2: return "nd";
            case 3: return "rd";
            default: return "th";
        }
    }
}
