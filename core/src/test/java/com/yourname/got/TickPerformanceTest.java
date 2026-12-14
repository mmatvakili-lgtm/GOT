package com.yourname.got;

import com.yourname.got.logic.Balance.BalanceConfig;
import com.yourname.got.logic.login.BotUser;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.system.KingdomUpdater;
import com.yourname.got.logic.system.SeasonalEvents;
import com.yourname.got.support.Check;
import com.yourname.got.support.TestWorld;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;

/**
 * A speed guard, not a benchmark: a long game with many bots must stay far below a generous time limit, so a change
 * that makes the update loop dramatically slower fails CI. The measured time is printed for tracking.
 */
class TickPerformanceTest {
    @Test
    void longGameWithManyBotsStaysFast() throws Exception {
        TestWorld.reset(true);
        File cfg = new File("balance.properties");
        Files.writeString(cfg.toPath(), String.join("\n",
            "bots.count=6", "bots.garrison=10", "bots.growth.perDay=3", "bots.garrison.max=80",
            "bots.build.enabled=1", "bots.train.perDay=4",
            "events.enabled=1", "events.chance.percent=50", "events.effect.percent=10", ""));
        BalanceConfig.reload();
        try {
            GameUser human = new GameUser("alice", "1234", 1);
            GameOfThrones g = new GameOfThrones("perf", 1, human);
            g.startGame();
            int days = 400;
            long t0 = System.nanoTime();
            for (int day = 1; day <= days; day++) {
                for (GameUser u : g.getUsers()) {
                    if (u == null) continue;
                    if (u instanceof BotUser b) {
                        b.reinforce(day);
                        b.develop(day);
                        b.train(day);
                    }
                    KingdomUpdater.updateKingdom(u.getKingdom(), g.getSpeed());
                }
                SeasonalEvents.onDayAdvanced(g, day);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000L;
            System.out.println("[perf] " + days + " days, " + g.getUsers().length + " kingdoms: " + ms + " ms ("
                + (ms / (double) days) + " ms/day)");
            Check.that(ms < 30_000L, "400 simulated days took " + ms + " ms (limit 30000)");
            Check.assertAll();
        } finally {
            cfg.delete();
            BalanceConfig.reload();
        }
    }
}
