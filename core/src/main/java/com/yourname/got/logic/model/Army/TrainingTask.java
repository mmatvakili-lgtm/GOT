package com.yourname.got.logic.model.Army;


import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.enums.*;
import com.yourname.got.logic.login.GameFileUtility;
import com.yourname.got.logic.model.Building.Building;
import com.yourname.got.logic.model.Building.Camp;
import com.yourname.got.logic.model.Kingdom;
import com.yourname.got.logic.util.Result;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;

public class TrainingTask implements Serializable {
    private static final long serialVersionUID = 221921894215379934L;
    private SoldierType type;
    private long startMillis = 0;
    private long requiredMillis;
    private Kingdom kingdom;

    public TrainingTask(SoldierType type, Kingdom kingdom , long startMillis ,int gameSpeed) {
        this.type = type;
        this.startMillis = startMillis;
        double realMinutes = type.buildTimeMinutes / gameSpeed
            / com.yourname.got.logic.research.Research.multiplier(kingdom, com.yourname.got.logic.research.Effect.TRAIN_SPEED)
            / SoldierLevels.trainSpeed(kingdom); // a better Barrack trains faster (1.0 at level 1)
        this.requiredMillis = (long)(realMinutes * 60 * 1000);
        this.kingdom = kingdom;
        GameLog.info(this);
    }


    public void start(){
        this.startMillis = com.yourname.got.logic.util.GameClock.now();
    }
    public boolean isStarted(){
        return startMillis != 0;
    }

    public boolean isCompleted() {
        if (!isStarted())
            return false;
        return (com.yourname.got.logic.util.GameClock.now() - startMillis) >= requiredMillis;
    }

    public long getRemainingMillis() {
        if (!isStarted()) return requiredMillis;
        long elapsed = com.yourname.got.logic.util.GameClock.now() - startMillis;
        return Math.max(0, requiredMillis - elapsed);
    }


    public Result finishTraining() {
        Soldier s = switch (type) {
            case ARCHER -> new Archer();
            case INFANTRY -> new Infantry();
            case CAVALRY -> new Cavalry();
            case SPY -> new Spy();
            default -> null;
        };

        if (s != null) {
            KingdomType kType = kingdom.getType();
            KingdomSoldierProfile profile = KingdomSoldierRegistry.getProfile(kType, type);
            if (profile != null) {
                s.setHealth(profile.getCustomHealth());
                s.setAttackPower(profile.getCustomAttack());
            }
        }

        boolean success = false;
        if (s != null && kingdom.getFreeSoldierSlots() > 0) {
            for (Building b : kingdom.getBuildings()) {
                if (b instanceof Camp camp && camp.isBuilt() && !camp.isDestroyed()) {
                    success = camp.addTrainedSoldier(s);
                    break; // capacity is shared by all camps, the first built camp is enough
                }
            }
        }

        long endMillis = com.yourname.got.logic.util.GameClock.now();
        TrainingLogEntry log = new TrainingLogEntry(type, startMillis, endMillis, success);
        kingdom.getTrainingLogs().add(log);

        String message;
        if (success) {
            message = "SUCCESS: " + type + " training completed and deployed.";
        } else {
            // The resources were paid when the task was queued: give them back
            // instead of silently losing both the soldier and the money.
            kingdom.addResources("Wood", type.woodCost);
            kingdom.addResources("Coin", type.coinCost);
            kingdom.addResources("Food", type.foodCost);
            message = "ERROR: " + type + " training completed but there is no free camp space. Resources were refunded.";
        }

        GameFileUtility.saveFullGameStateSoon(kingdom.getOwner().getGame());

        return new Result(success, message);
    }

    public SoldierType getType() {
        return type;
    }

    public long getStartMillis() {
        return startMillis;
    }

    public long getRequireMillies() {
        return requiredMillis;
    }

    public Kingdom getKingdom() {
        return kingdom;
    }

    @Override
    public String toString() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        return "TrainingTask{" +
            "type=" + type +
            ", startMillis=" + fmt.format(new Date(startMillis)) +
            //", requiredMillis=" + fmt.format(new Date(requiredMillis)) +
            ", endMillis=" + fmt.format(new Date(startMillis + requiredMillis)) +
            ", kingdom=" + kingdom.getType() +
            '}';
    }
}
