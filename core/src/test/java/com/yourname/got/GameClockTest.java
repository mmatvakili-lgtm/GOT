package com.yourname.got;

import com.yourname.got.logic.Balance.BalanceConfig;
import com.yourname.got.logic.login.GameFileUtility;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.Building.Mine;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.system.AfkAutopilot;
import com.yourname.got.logic.system.FeatureSettings;
import com.yourname.got.logic.util.GameClock;
import com.yourname.got.support.Check;
import com.yourname.got.support.TestWorld;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.nio.file.Files;
import java.util.Set;

/** Freezing the game clock stops everything, survives a save, and the autopilot only helps absent players. */
class GameClockTest {
    @Test
    void freezeStopsTimeAndResumeContinues() throws Exception {
        TestWorld.reset(true);
        long a = GameClock.now();
        Thread.sleep(30);
        Check.that(GameClock.now() > a, "time runs when not frozen");

        GameClock.freeze(null);
        long f1 = GameClock.now();
        Thread.sleep(80);
        Check.that(GameClock.now() == f1, "frozen: time does not move");
        Check.that(GameClock.isFrozen(), "reports frozen");

        Thread.sleep(80);
        GameClock.resume(null);
        long r = GameClock.now();
        Check.that(r >= f1 && r - f1 < 60, "resumed exactly where it stopped, not " + (r - f1) + " ms later");
        Thread.sleep(30);
        Check.that(GameClock.now() > r, "runs again after resume");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void frozenGameDoesNotProgressAndStaysFrozenAfterSaveAndLoad() throws Exception {
        TestWorld.reset(true);
        GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
        GameOfThrones g = new GameOfThrones("frozen", 1, u1);
        g.addPlayer(u2);
        g.startGame();
        Kingdom k = u1.getKingdom();
        Mine m = new Mine("WOOD", k);
        m.startConstruction(1);

        GameClock.freeze(g);
        float p1 = m.getWorkProgress(1);
        long day1 = g.getGameTime().getDay();
        Thread.sleep(1200);
        g.getGameTime().updateTime();
        Check.that(m.getWorkProgress(1) == p1, "construction does not advance while frozen");
        Check.that(g.getGameTime().getDay() == day1, "the day does not advance while frozen");

        // serialize and read back: the freeze is part of the game file
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(g); }
        GameOfThrones back;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            back = (GameOfThrones) in.readObject();
        }
        GameClock.reset();
        Check.that(!GameClock.isFrozen(), "a fresh process starts running");
        GameClock.activate(back);
        Check.that(GameClock.isFrozen(), "the loaded game is still frozen");
        GameClock.resume(back);
        Check.that(!GameClock.isFrozen() && back.getClockFrozenAt() == null, "resume clears the saved freeze");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void advanceMovesTheClockForwardFrozenOrRunning() throws Exception {
        TestWorld.reset(true);
        long a = GameClock.now();
        GameClock.advance(null, 3_600_000L);
        Check.that(GameClock.now() - a >= 3_600_000L && GameClock.now() - a < 3_605_000L, "running clock jumped one hour");
        GameClock.freeze(null);
        long f = GameClock.now();
        GameClock.advance(null, 1000L);
        Check.that(GameClock.now() == f + 1000L, "frozen clock moves by exactly the amount");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void checkpointsRestoreTheSameMoment() throws Exception {
        TestWorld.reset(true);
        GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
        GameOfThrones g = new GameOfThrones("cp", 1, u1);
        g.addPlayer(u2);
        g.startGame();
        GameClock.freeze(g);
        String file = GameFileUtility.saveCheckpoint(g, "Mid game!");
        Check.that(file != null && file.endsWith("__Mid game.ser"), "checkpoint saved with a safe name: " + file);
        Check.that(GameFileUtility.listCheckpoints(g).contains(file), "it is listed");
        GameOfThrones restored = GameFileUtility.restoreCheckpoint(g, file);
        Check.that(restored != null && restored.getClockFrozenAt() != null, "restored game comes back frozen");
        Check.that(GameFileUtility.restoreCheckpoint(g, "../evil.ser") == null, "paths outside the folder are refused");
        for (int i = 0; i < 4; i++) { Thread.sleep(1100); GameFileUtility.saveCheckpoint(g, "Before skip " + i); }
        GameFileUtility.pruneCheckpoints(g, "Before skip", 2);
        int left = 0;
        for (String c : GameFileUtility.listCheckpoints(g)) if (c.contains("Before skip")) left++;
        Check.that(left == 2, "only the newest 2 automatic checkpoints are kept, found " + left);
        Check.that(GameFileUtility.listCheckpoints(g).contains(file), "named checkpoints are never pruned");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void restoredCheckpointIsNeverOverwrittenByTheOldGame() throws Exception {
        TestWorld.reset(true);
        GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
        GameOfThrones g = new GameOfThrones("retire", 1, u1);
        g.addPlayer(u2);
        g.startGame();
        GameClock.freeze(g);
        String file = GameFileUtility.saveCheckpoint(g, "Start");
        GameOfThrones restored = GameFileUtility.restoreCheckpoint(g, file);
        Check.that(restored != null, "restored");
        Check.that(g.isRetired() && !restored.isRetired(), "the old game is retired, the restored one is not");
        java.io.File main = GameFileUtility.mainSaveFile(g);
        byte[] bytes = java.nio.file.Files.readAllBytes(main.toPath());
        GameFileUtility.saveFullGameStateSoon(g);
        GameFileUtility.flushPendingSave();
        GameFileUtility.saveFullGameState(g);
        GameFileUtility.updateGame(g);
        Check.that(java.util.Arrays.equals(bytes, java.nio.file.Files.readAllBytes(main.toPath())), "the old game cannot overwrite the restored save");
        GameFileUtility.saveFullGameState(restored);
        Check.that(GameFileUtility.listCheckpoints(restored).contains(file), "the restored game still has its checkpoints");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void autopilotHelpsOnlyAbsentPlayersWhenSwitchedOn() throws Exception {
        TestWorld.reset(true);
        File f = new File("balance.properties");
        Files.writeString(f.toPath(), "afk.enabled=0\n");
        BalanceConfig.reload();
        try {
            GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
            GameOfThrones g = new GameOfThrones("afk", 1, u1);
            g.addPlayer(u2);
            g.startGame();
            int before = u2.getKingdom().getBuildings().size();

            // pretend bob was last seen long ago (far more than 5 game days)
            Field(g, "lastSeen", new java.util.HashMap<Integer, Long>(java.util.Map.of(
                u1.getId(), GameClock.now(), u2.getId(), GameClock.now() - 7L * 24 * 3600 * 1000 / Math.max(1, g.getSpeed()) - 5000L)));

            AfkAutopilot.tick(g, Set.of(u1.getId()));
            Check.that(u2.getKingdom().getBuildings().size() == before, "switched off: nothing is done");

            Check.that(FeatureSettings.set("afk.enabled", "1").isSuccess(), "switch on");
            AfkAutopilot.tick(g, Set.of(u1.getId(), u2.getId()));
            Check.that(u2.getKingdom().getBuildings().size() == before, "a present player is never helped");

            Field(g, "lastSeen", new java.util.HashMap<Integer, Long>(java.util.Map.of(
                u1.getId(), GameClock.now(), u2.getId(), GameClock.now() - 7L * 24 * 3600 * 1000 / Math.max(1, g.getSpeed()) - 5000L)));
            AfkAutopilot.tick(g, Set.of(u1.getId()));
            Check.that(u2.getKingdom().getBuildings().size() > before, "an absent player gets a building");
            Check.assertAll();
        } finally {
            f.delete();
            BalanceConfig.reload();
            GameClock.reset();
        }
    }

    private static void Field(Object o, String name, Object value) throws Exception {
        java.lang.reflect.Field fld = o.getClass().getDeclaredField(name);
        fld.setAccessible(true);
        fld.set(o, value);
    }
}
