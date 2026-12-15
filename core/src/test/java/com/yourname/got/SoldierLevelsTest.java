package com.yourname.got;

import com.yourname.got.logic.Balance.BalanceConfig;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.Army.SoldierLevels;
import com.yourname.got.logic.model.Army.TrainingTask;
import com.yourname.got.logic.model.Building.*;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.GameClock;
import com.yourname.got.support.Check;
import com.yourname.got.support.TestWorld;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;

/** Soldier levels and the Barrack effect. */
class SoldierLevelsTest {
    private static void setLevel(Building b, int level) throws Exception {
        Field f = Building.class.getDeclaredField("level");
        f.setAccessible(true);
        f.setInt(b, level);
    }

    private static Kingdom setup(Barrack[] out) throws Exception {
        GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
        GameOfThrones g = new GameOfThrones("lvl", 1, u1);
        g.addPlayer(u2);
        g.startGame();
        Kingdom k = u1.getKingdom();
        Camp c = new Camp(k); c.markAsBuilt(); k.getBuildings().add(c);
        Barrack b = new Barrack(k); b.markAsBuilt(); b.setStatus(com.yourname.got.logic.enums.Status.stable); k.getBuildings().add(b);
        for (String res : new String[]{"Wood", "Coin", "Food"}) {
            Storage st = new Storage(res, k); st.markAsBuilt(); k.addStorage(st); k.getBuildings().add(st);
        }
        k.addResources("Wood", 500000); k.addResources("Coin", 500000); k.addResources("Food", 500000);
        out[0] = b;
        return k;
    }

    @Test
    void levelOneChangesNothingAndUpgradeNeedsBarrack() throws Exception {
        TestWorld.reset(true);
        BalanceConfig.reload();
        Barrack[] bb = new Barrack[1];
        Kingdom k = setup(bb);
        Check.that(SoldierLevels.level(k, SoldierType.INFANTRY) == 1, "starts at level 1");
        Check.that(SoldierLevels.multiplier(k, SoldierType.INFANTRY) == 1.0, "level 1 = no bonus");
        Check.that(SoldierLevels.trainingPlaces(k) == 1, "one training place with a level 1 Barrack");
        Check.that(SoldierLevels.blocker(k, SoldierType.INFANTRY) != null, "level 2 needs a level 2 Barrack");

        setLevel(bb[0], 2);
        Check.that(SoldierLevels.blocker(k, SoldierType.INFANTRY) == null, "possible with a level 2 Barrack");
        int woodBefore = k.getTotalResources("Wood");
        Check.that(SoldierLevels.startUpgrade(k, SoldierType.INFANTRY, 1).isSuccess(), "upgrade started");
        Check.that(k.getTotalResources("Wood") < woodBefore, "resources are paid");
        Check.that(SoldierLevels.isUpgrading(k, SoldierType.INFANTRY), "upgrading");
        Check.that(!SoldierLevels.startUpgrade(k, SoldierType.INFANTRY, 1).isSuccess(), "no second upgrade at the same time");
        Check.that(SoldierLevels.level(k, SoldierType.INFANTRY) == 1, "still level 1 while upgrading");

        GameClock.advance(k.getOwner().getGame(), 3L * 60 * 60 * 1000);
        SoldierLevels.update(k);
        Check.that(SoldierLevels.level(k, SoldierType.INFANTRY) == 2, "level 2 after the time");
        Check.that(Math.abs(SoldierLevels.multiplier(k, SoldierType.INFANTRY) - 1.15) < 1e-9, "+15%");
        Check.that(SoldierLevels.level(k, SoldierType.ARCHER) == 1, "other types unchanged");
        Check.that(SoldierLevels.blocker(k, SoldierType.INFANTRY) != null, "level 3 needs a level 3 Barrack");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void switchedOffMeansOldBehaviour() throws Exception {
        TestWorld.reset(true);
        File f = new File("balance.properties");
        Files.writeString(f.toPath(), "levels.enabled=0\n");
        BalanceConfig.reload();
        try {
            Barrack[] bb = new Barrack[1];
            Kingdom k = setup(bb);
            setLevel(bb[0], 3);
            k.setSoldierLevel(SoldierType.CAVALRY, 3);
            Check.that(SoldierLevels.multiplier(k, SoldierType.CAVALRY) == 1.0, "no bonus when switched off");
            Check.that(SoldierLevels.trainingPlaces(k) == 1, "one place when switched off");
            Check.that(SoldierLevels.trainSpeed(k) == 1.0, "no speed bonus when switched off");
            Check.that(SoldierLevels.blocker(k, SoldierType.INFANTRY) != null, "cannot upgrade when switched off");
            Check.assertAll();
        } finally {
            f.delete();
            BalanceConfig.reload();
            GameClock.reset();
        }
    }

    @Test
    void barrackLevelGivesParallelTraining() throws Exception {
        TestWorld.reset(true);
        BalanceConfig.reload();
        Barrack[] bb = new Barrack[1];
        Kingdom k = setup(bb);
        setLevel(bb[0], 2);
        Check.that(SoldierLevels.trainingPlaces(k) == 2, "two places");
        for (int i = 0; i < 4; i++) Check.that(bb[0].trainSoldier(SoldierType.INFANTRY, 1), "queued " + i);
        java.util.List<TrainingTask> t = new java.util.ArrayList<>();
        for (TrainingTask x : k.getTrainingQueue()) t.add(x);
        Check.that(t.size() == 4, "four tasks");
        long gap01 = Math.abs(t.get(1).getStartMillis() - t.get(0).getStartMillis());
        Check.that(gap01 < 1000, "first two start together, gap " + gap01);
        Check.that(t.get(2).getStartMillis() >= t.get(0).getStartMillis() + t.get(0).getRequireMillies() - 1, "third waits for the first");
        // old rule for a level 1 Barrack: strictly one after the other
        setLevel(bb[0], 1);
        TrainingTask last = t.get(3);
        bb[0].trainSoldier(SoldierType.INFANTRY, 1);
        TrainingTask added = null;
        for (TrainingTask x : k.getTrainingQueue()) added = x;
        Check.that(added.getStartMillis() == last.getStartMillis() + last.getRequireMillies(), "level 1 Barrack: one after the other");
        GameClock.reset();
        Check.assertAll();
    }

    @Test
    void oldSavesLoadAsLevelOne() throws Exception {
        TestWorld.reset(true);
        BalanceConfig.reload();
        Barrack[] bb = new Barrack[1];
        Kingdom k = setup(bb);
        Field a = Kingdom.class.getDeclaredField("soldierLevels"); a.setAccessible(true);
        Field b = Kingdom.class.getDeclaredField("soldierLevelUpEnd"); b.setAccessible(true);
        Check.that(a.get(k) == null && b.get(k) == null, "no data until used");
        Check.that(SoldierLevels.level(k, SoldierType.ARCHER) == 1, "null = level 1");
        Check.that(SoldierLevels.update(k).isEmpty(), "update with nothing is safe");
        Check.assertAll();
    }
}
