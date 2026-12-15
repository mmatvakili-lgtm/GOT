package com.yourname.got.logic.model.Army;

import com.yourname.got.logic.Balance.BalanceConfig;
import com.yourname.got.logic.Config.GameConfig;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.model.Building.Barrack;
import com.yourname.got.logic.model.Building.Building;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.GameClock;
import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.util.Result;

import java.util.ArrayList;
import java.util.List;

/**
 * Soldier levels and what the Barrack does (balance.properties: levels.*, admin panel "Military").
 *
 *  - Infantry, Archers and Cavalry each have a level 1..3 PER KINGDOM (not per soldier): an upgrade improves every
 *    soldier of that type, the ones you already have and the ones you train later.
 *  - A level needs a Barrack of at least that level (Barrack level 2 allows level 2, level 3 allows level 3).
 *  - Each level above 1 adds levels.bonus.percent % attack power and toughness in battle (level 1 = no change at all).
 *  - The Barrack level also speeds training up (+10% per level above 1) and gives one training place per level, so a
 *    level 3 Barrack trains three soldiers at the same time.
 *  - Level 1 and a level 1 Barrack behave exactly like before. With levels.enabled=0 everything is as before.
 */
public final class SoldierLevels {
    public static final int MAX_LEVEL = 3;

    private SoldierLevels() {}

    public static boolean enabled() {
        return BalanceConfig.integer("levels.enabled", 1, 0, 1) == 1;
    }

    private static int bonusPercent() { return BalanceConfig.integer("levels.bonus.percent", 15, 0, 100); }
    private static int costPercent() { return BalanceConfig.integer("levels.cost.percent", 100, 10, 500); }
    private static int timePercent() { return BalanceConfig.integer("levels.time.percent", 100, 10, 500); }

    public static boolean isLevelled(SoldierType t) {
        return t == SoldierType.INFANTRY || t == SoldierType.ARCHER || t == SoldierType.CAVALRY;
    }

    // ------------------------------------------------------------------ levels and bonuses
    public static int level(Kingdom k, SoldierType t) {
        if (k == null || !isLevelled(t) || !enabled()) return 1;
        return Math.max(1, Math.min(MAX_LEVEL, k.getSoldierLevel(t)));
    }

    /** 1.0 = no bonus. Used for attack power and (as "damage / multiplier") for toughness. */
    public static double multiplier(Kingdom k, SoldierType t) {
        int lvl = level(k, t);
        return 1.0 + (lvl - 1) * bonusPercent() / 100.0;
    }

    // ------------------------------------------------------------------ barrack
    /** Level of the best built Barrack (0 = none). */
    public static int barrackLevel(Kingdom k) {
        int best = 0;
        if (k == null) return 0;
        for (Building b : k.getBuildings()) {
            if (b instanceof Barrack && b.isBuilt() && !b.isDestroyed()) best = Math.max(best, Math.max(1, b.getLevel()));
        }
        return best;
    }

    /** Soldiers that can be trained at the same time. */
    public static int trainingPlaces(Kingdom k) {
        return enabled() ? Math.max(1, barrackLevel(k)) : 1;
    }

    /** Training time divisor from the Barrack level (1.0 at level 1). */
    public static double trainSpeed(Kingdom k) {
        return enabled() ? 1.0 + 0.10 * (Math.max(1, barrackLevel(k)) - 1) : 1.0;
    }

    /** Highest soldier level the current Barrack allows. */
    public static int allowedLevel(Kingdom k) {
        return Math.max(1, Math.min(MAX_LEVEL, barrackLevel(k)));
    }

    // ------------------------------------------------------------------ upgrades
    /** {wood, stone, coin, food} to reach this level (10x the unit price for level 2, 25x for level 3). */
    public static int[] cost(SoldierType t, int toLevel) {
        int factor = toLevel <= 2 ? 10 : 25;
        int pct = costPercent();
        return new int[]{
            (int) ((long) t.woodCost * factor * pct / 100), 0,
            (int) ((long) t.coinCost * factor * pct / 100),
            (int) ((long) t.foodCost * factor * pct / 100)};
    }

    /** Real seconds an upgrade takes at this game speed. */
    public static int seconds(SoldierType t, int toLevel, int gameSpeed) {
        double baseMinutes = (toLevel <= 2 ? 3.0 : 6.0) * timePercent() / 100.0;
        return GameConfig.adjustTime((int) Math.max(1, Math.round(baseMinutes)), gameSpeed);
    }

    public static boolean isUpgrading(Kingdom k, SoldierType t) {
        return k != null && isLevelled(t) && k.getSoldierLevelUpEnd(t) > 0;
    }

    public static long remainingMillis(Kingdom k, SoldierType t) {
        if (!isUpgrading(k, t)) return 0;
        return Math.max(0, k.getSoldierLevelUpEnd(t) - GameClock.now());
    }

    /** Why this upgrade is not possible right now, or null when it is. */
    public static String blocker(Kingdom k, SoldierType t) {
        if (!enabled()) return "Soldier levels are switched off.";
        if (!isLevelled(t)) return "This soldier cannot be upgraded.";
        if (isUpgrading(k, t)) return "Already upgrading.";
        int cur = level(k, t);
        if (cur >= MAX_LEVEL) return "Maximum level.";
        int to = cur + 1;
        if (barrackLevel(k) < to) return "Needs a Barrack of level " + to + " (yours: " + barrackLevel(k) + ").";
        int[] c = cost(t, to);
        if (!k.canAffordResources(c[0], c[1], c[2], c[3])) return "Not enough resources.";
        return null;
    }

    public static Result startUpgrade(Kingdom k, SoldierType t, int gameSpeed) {
        String why = blocker(k, t);
        if (why != null) return new Result(false, why);
        int to = level(k, t) + 1;
        int[] c = cost(t, to);
        k.detuctResources(c[0], c[1], c[2], c[3]);
        long end = GameClock.now() + seconds(t, to, gameSpeed) * 1000L;
        k.setSoldierLevelUpEnd(t, end);
        GameLog.info("Soldier upgrade started: " + t + " -> level " + to);
        return new Result(true, t + " upgrade to level " + to + " started.");
    }

    /** Finishes upgrades whose time is over. Returns the messages for the player. */
    public static List<String> update(Kingdom k) {
        List<String> messages = new ArrayList<>();
        if (k == null) return messages;
        for (SoldierType t : new SoldierType[]{SoldierType.INFANTRY, SoldierType.ARCHER, SoldierType.CAVALRY}) {
            long end = k.getSoldierLevelUpEnd(t);
            if (end > 0 && GameClock.now() >= end) {
                k.setSoldierLevelUpEnd(t, 0L);
                int lvl = Math.min(MAX_LEVEL, k.getSoldierLevel(t) + 1);
                k.setSoldierLevel(t, lvl);
                String msg = "Soldier upgrade complete: " + t + " is now level " + lvl + " (+" + (lvl - 1) * bonusPercent() + "% attack and toughness).";
                messages.add(msg);
                if (k.getOwner() != null && k.getOwner().getGame() != null) {
                    k.getOwner().getGame().sendSystemNotificationToUser(k.getOwner(), "Soldier upgrade", msg);
                }
            }
        }
        return messages;
    }

    public static int bonusPercentFor(int level) {
        return (Math.max(1, level) - 1) * bonusPercent();
    }
}
