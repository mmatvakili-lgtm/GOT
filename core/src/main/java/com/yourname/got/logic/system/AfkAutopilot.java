package com.yourname.got.logic.system;

import com.yourname.got.logic.Balance.BalanceConfig;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.login.BotUser;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.GameClock;
import com.yourname.got.logic.util.GameLog;

import java.util.Set;

/**
 * Looks after the kingdom of a player who has stayed away (balance.properties: afk.enabled, OFF by default).
 *
 * "Away" means: the game has been played by somebody else for afk.after.days game days without this player showing
 * up. From then on, for at most afk.max.days game days, once per game day it
 *   - keeps the kingdom running (production, finished buildings, training queue),
 *   - builds one thing through exactly the same rules and costs as a player (BotBuilder),
 *   - queues afk.train.perDay soldiers in the Barrack (normal cost).
 * It never attacks, never touches the army or the player's choices beyond that, and it stops the moment the player
 * is back (the presence time is refreshed every tick for the player who is playing). Frozen time does not count.
 */
public final class AfkAutopilot {
    private static final SoldierType[] TRAIN_ORDER = {SoldierType.INFANTRY, SoldierType.ARCHER, SoldierType.CAVALRY};

    private AfkAutopilot() {}

    public static boolean enabled() {
        return BalanceConfig.integer("afk.enabled", 0, 0, 1) == 1;
    }

    /** Game days a player has been away. */
    static long absentDays(GameOfThrones game, GameUser user) {
        long millis = Math.max(0L, GameClock.now() - game.lastSeenOf(user.getId()));
        return (millis / 1000L) * Math.max(1, game.getSpeed()) / (24L * 60L * 60L);
    }

    /** One game tick. {@code present} = ids of the players whose game loop is running (they are, by definition, not away). */
    public static void tick(GameOfThrones game, Set<Integer> present) {
        if (game == null) return;
        for (int id : present) game.markPresent(id);
        if (!enabled()) return;

        GameUser[] all = game.getUsers();
        if (all == null) return;
        int after = BalanceConfig.integer("afk.after.days", 5, 1, 60);
        int max = BalanceConfig.integer("afk.max.days", 10, 1, 60);
        int train = BalanceConfig.integer("afk.train.perDay", 3, 0, 20);
        int day = game.getGameTime().getDay();

        for (GameUser u : all) {
            if (u == null || BotUser.isBot(u) || present.contains(u.getId())) continue;
            Kingdom k = u.getKingdom();
            if (k == null || k.getCastle() == null || k.getCastle().isDestroyed()) continue;
            try {
                long away = absentDays(game, u);
                if (away < after || away >= (long) after + max) continue; // not away long enough, or helped long enough

                KingdomUpdater.updateKingdom(k, game.getSpeed()); // production and completed work, like a bot's kingdom
                if (day <= game.getAfkLastDay(u.getId())) continue; // the daily help is given once per game day
                game.setAfkLastDay(u.getId(), day);

                String built = BotBuilder.buildOne(game, u);
                if (train > 0 && k.getFirstAvailableBarrack() != null) {
                    k.getArmyManager().trainSoldiers(TRAIN_ORDER[day % TRAIN_ORDER.length], train, k, game.getSpeed());
                }
                GameLog.info("Autopilot for " + u.getUsername() + " (away " + away + " days): "
                    + (built != null ? "started " + built : "nothing to build"));
            } catch (RuntimeException e) {
                GameLog.error("Autopilot failed for " + u.getUsername() + " (the game goes on): " + e);
            }
        }
    }
}
