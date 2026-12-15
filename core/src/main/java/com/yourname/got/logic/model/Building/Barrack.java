package com.yourname.got.logic.model.Building;


import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.Balance.GameBalance;
import com.yourname.got.logic.enums.SoldierType;
import com.yourname.got.logic.model.Army.TrainingTask;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.MyLinkedList;
import com.yourname.got.logic.util.Result;

import java.io.Serializable;

public class Barrack extends Building implements Serializable {
    private Kingdom owner;

    public Barrack( Kingdom owner) {
        super("Barrack", 1, 150, 60, 60);
        this.owner = owner;
    }

    public boolean trainSoldier (SoldierType type, int gameSpeed) {
        if (!this.isActiveBuilding()) {
            GameLog.info("⛔ Barrack is not available right now");
            return false;
        }
        if (type == SoldierType.SPY && owner.hasSpy()) {
            GameLog.info("⛔ جاسوس قبلاً ساخته شده یا در حال آموزش است.");
            return false;
        }

        // Capacity check: soldiers at home + soldiers away on missions + soldiers already queued
        // must stay below the total capacity of all built camps.
        if (owner.getTotalSoldierCapacity() == 0) {
            GameLog.info(" No active Camp exists. Cannot train " + type);
            return false;
        }
        if (owner.getFreeTrainingSlots() <= 0) {
            GameLog.info(" Army capacity is full. Cannot train " + type);
            return false;
        }

        int foodCost = type.foodCost;
        int woodCost = type.woodCost;
        int coinCost = type.coinCost;

        GameLog.info(type + " training cost: " + woodCost + " WOOD " + coinCost + " COIN " + foodCost + " FOOD");

        if (!owner.canAffordResources(woodCost, 0, coinCost, foodCost)) {
            GameLog.info("⛔ Not enough resources to train " + type);
            return false;
        }

        owner.detuctResources(woodCost, 0, coinCost, foodCost);

        MyLinkedList<TrainingTask> queue = owner.getTrainingQueue();
        // One training place per Barrack level: a new soldier starts when the one that is N places earlier in the queue
        // is done (N = 1 is the old "one after the other").
        int places = com.yourname.got.logic.model.Army.SoldierLevels.trainingPlaces(owner);
        long startTime;
        if (queue.size() < places) {
            startTime = com.yourname.got.logic.util.GameClock.now();
        } else {
            TrainingTask blocking = queue.get(queue.size() - places);
            startTime = blocking.getStartMillis() + blocking.getRequireMillies();
        }

        // سازنده دقیقاً با پارامترهای TrainingTask شما تنظیم شده است
        owner.getTrainingQueue().add(new TrainingTask(type, owner, startTime, gameSpeed));
        GameLog.info("⏳ Training " + type + " added to queue.");
        return true;
    }

    // Notifications are grouped: a long queue gives ONE "started" message and ONE summary, not one message per soldier.
    // (Transient: only the notification bookkeeping, never saved.)
    private transient boolean batchRunning;
    private transient java.util.Map<com.yourname.got.logic.enums.SoldierType, Integer> doneByType;
    private transient int refusedCount;
    private transient long firstPendingMillis;
    private static final long SUMMARY_EVERY_MILLIS = 15_000L; // a very long queue still reports every 15 seconds

    public MyLinkedList<String> updateTrainingQueue() {
        MyLinkedList<String> messages = new MyLinkedList<>();
        MyLinkedList<TrainingTask> queue = owner.getTrainingQueue();

        if (queue != null && !queue.isEmpty()) {
            TrainingTask task = queue.getHead().data;
            if (!task.isStarted()) {
                task.start();
                if (!batchRunning) {
                    batchRunning = true;
                    messages.add("SYSTEM::Training for " + task.getType() + " has started.");
                }
            }

            // With several training places more than one soldier can be ready: finish every completed task.
            java.util.List<TrainingTask> snapshot = new java.util.ArrayList<>();
            for (TrainingTask t : queue) snapshot.add(t);
            for (TrainingTask t : snapshot) {
                if (!t.isCompleted()) continue;
                Result result = t.finishTraining();
                if (doneByType == null) doneByType = new java.util.EnumMap<>(com.yourname.got.logic.enums.SoldierType.class);
                if (firstPendingMillis == 0L) firstPendingMillis = com.yourname.got.logic.util.GameClock.now();
                if (result.isSuccess()) doneByType.merge(t.getType(), 1, Integer::sum);
                else refusedCount++;

                // Always remove the finished task (a refused one was refunded by finishTraining).
                queue.remove(t);
            }
        }

        boolean queueEmpty = queue == null || queue.isEmpty();
        boolean due = firstPendingMillis != 0L
            && com.yourname.got.logic.util.GameClock.now() - firstPendingMillis >= SUMMARY_EVERY_MILLIS;
        if ((queueEmpty || due) && (firstPendingMillis != 0L)) {
            messages.add(trainingSummary());
            doneByType = null;
            refusedCount = 0;
            firstPendingMillis = 0L;
        }
        if (queueEmpty) batchRunning = false;
        return messages;
    }

    private String trainingSummary() {
        int total = 0;
        StringBuilder sb = new StringBuilder();
        if (doneByType != null) {
            for (java.util.Map.Entry<com.yourname.got.logic.enums.SoldierType, Integer> e : doneByType.entrySet()) {
                total += e.getValue();
                if (sb.length() > 0) sb.append(", ");
                sb.append(e.getValue()).append(' ').append(e.getKey());
            }
        }
        if (refusedCount > 0 && total == 0) {
            return "ERROR: " + refusedCount + " soldier(s) finished training but there is no free camp space. Resources were refunded.";
        }
        String text = (total == 1)
            ? "SUCCESS: " + sb + " training completed and deployed."
            : "SUCCESS: Training finished - " + sb + " deployed.";
        if (refusedCount > 0) {
            text += " " + refusedCount + " more could not be housed (no free camp space) and were refunded.";
        }
        return text;
    }

    public void printTrainingQueueStatus() {
        final String RESET = "\u001B[0m";
        final String GREEN = "\u001B[32m";
        final String YELLOW = "\u001B[33m";
        final String CYAN = "\u001B[36m";
        final String GRAY = "\u001B[90m";

        MyLinkedList<TrainingTask> queue = owner.getTrainingQueue();
        if (queue.isEmpty()) {
            GameLog.info("📭 " + GRAY + "Training queue is empty." + RESET);
            return;
        }

        GameLog.info("📋 " + CYAN + "Training Queue:" + RESET);
        for (TrainingTask task : queue) {
            long remainingMillis = task.getRemainingMillis();
            String status;
            String color;

            if (task.isCompleted()) {
                status = "✅ Completed";
                color = GREEN;
            } else if (task.isStarted()) {
                long totalSeconds = remainingMillis / 1000;
                long minutes = totalSeconds / 60;
                long seconds = totalSeconds % 60;
                String timeStr = String.format("%02dm %02ds", minutes, seconds);
                status = "⏳ Remaining: " + timeStr;
                color = YELLOW;
            } else {
                status = "🕓 Waiting to start";
                color = GRAY;
            }

            GameLog.info(" - " + task.getType() + " → " + color + status + RESET);
        }
    }

    private Camp getCampFromKingdom() {
        for (Building b : owner.getBuildings()) {
            if (b instanceof Camp && b.isActiveBuilding()) {
                return (Camp) b;
            }
        }
        return null;
    }

    @Override
    public boolean upgrade(int gameSpeed) {
        GameLog.info("🏋️‍♂️ Barrack start to upgrade to level " + level);
        startUpgrade(gameSpeed);
        return true;
    }

    @Override
    public boolean repair(int gameSpeed) {
        GameLog.info("🏋️‍♂️ Barrack start to repair " );
        startRepair(gameSpeed);
        return true;
    }

    @Override
    public int getRawRepairTime() {
        return GameBalance.getMilitaryRepairTime("BARRACK", this.level);
    }
    @Override
    public int getRawUpgradeTime() {
        return GameBalance.getMilitaryBuildTime("BARRACK", this.level);
    }
    @Override
    public int getRawBuildTime() {
        return GameBalance.getMilitaryBuildTime("BARRACK", this.level);
    }
    public Kingdom getKingdom() {
        return owner;
    }
}
