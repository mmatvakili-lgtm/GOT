package com.yourname.got.logic.model.Army;

import com.yourname.got.logic.enums.KingdomType;

public class HeroFactory {

    public static Hero createHeroFor(KingdomType type) {
        switch (type) {
            case WINTERFELL:
                return new Hero("Direwolves", type,
                        "Wild wolves of the North, resistant to the cold and to White Walker attacks",
                        5, 500, 600, true , 300 , 300);

            case EYRIE:
                return new Hero("Brave Knight", type,
                        "Mountain knight with strong defense and resistance to direct attacks",
                        5, 300, 700, false , 350 , 350);

            case IRON_ISLANDS:
                return new Hero("Ironborn Reaver", type,
                        "Ruthless pirate, expert in surprise naval raids",
                        5, 600, 400, true , 300 , 300);

            case CASTERLY_ROCK:
                return new Hero("Lion Commander", type,
                        "Powerful commander with a professional army and advanced equipment",
                        5, 650, 450, false , 400 , 400);

            case STORMS_END:
                return new Hero("Theurgist", type,
                        "Defending sorcerer, resistant to final assaults and strengthening the wall",
                        5, 400, 650, true , 250 , 250);

            case HIGHGARDEN:
                return new Hero("Green Warden", type,
                        "Guardian of nature, boosting food and farming production",
                        5, 350, 400, true , 350 , 350);

            case DRAGONSTONE:
                return new Hero("Dragons", type,
                        "Targaryen dragons, unmatched destructive power in air and ground battles",
                        5, 800, 300, false , 350 , 350);

            default:
                return null;
        }
    }
}
