package com.yourname.got;

import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.model.Army.TrainingTask;
import com.yourname.got.logic.model.Building.*;
import com.yourname.got.logic.model.GameOfThrones;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.MyLinkedList;
import com.yourname.got.support.Check;
import com.yourname.got.support.TestWorld;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

/** A long training queue gives one "started" message and one summary, not one message per soldier. */
class TrainingNoticeTest {
    @Test
    void queueOfFiveGivesTwoMessages() throws Exception {
        TestWorld.reset(true);
        GameUser u1 = new GameUser("alice", "1234", 1), u2 = new GameUser("bob", "1234", 2);
        GameOfThrones g = new GameOfThrones("notice", 1, u1);
        g.addPlayer(u2);
        g.startGame();
        Kingdom k = u1.getKingdom();
        Camp c = new Camp(k); c.markAsBuilt(); k.getBuildings().add(c);
        Barrack b = new Barrack(k); b.markAsBuilt(); b.setStatus(com.yourname.got.logic.enums.Status.stable); k.getBuildings().add(b);
        for (String res : new String[]{"Wood", "Coin", "Food"}) {
            Storage st = new Storage(res, k); st.markAsBuilt(); k.addStorage(st); k.getBuildings().add(st);
        }
        k.addResources("Wood", 100000); k.addResources("Coin", 100000); k.addResources("Food", 100000);
        for (int i = 0; i < 5; i++) Check.that(b.trainSoldier(SoldierType.INFANTRY, 1), "queued " + i);

        // every task started long ago, so each tick finishes the head of the queue
        Field f = TrainingTask.class.getDeclaredField("startMillis");
        f.setAccessible(true);
        int messages = 0;
        String summary = null;
        for (int tick = 0; tick < 12; tick++) {
            for (TrainingTask t : k.getTrainingQueue()) if (t.isStarted()) f.setLong(t, 1000L);
            MyLinkedList<String> out = b.updateTrainingQueue();
            for (String m : out) { messages++; if (m.contains("Training finished") || m.contains("training completed")) summary = m; }
        }
        Check.that(k.getTrainingQueue().isEmpty(), "the whole queue was trained");
        Check.that(messages == 2, "one start message + one summary, got " + messages);
        Check.that(summary != null && summary.contains("5 INFANTRY"), "the summary counts them: " + summary);
        Check.assertAll();
    }
}
