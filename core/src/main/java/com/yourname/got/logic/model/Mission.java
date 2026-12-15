
package com.yourname.got.logic.model;


import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.login.BattleLogger;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.enums.*;
import com.yourname.got.logic.model.Army.BattleShip;
import com.yourname.got.logic.model.Army.DefenceManager;
import com.yourname.got.logic.model.Army.SoldierUnit;
import com.yourname.got.logic.model.Army.Hero;
import com.yourname.got.logic.model.Building.*;
import com.yourname.got.logic.util.*;
import com.yourname.got.mediator.GameMediator;

import java.io.Serializable;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Mission implements Serializable {

    private static final long serialVersionUID = 3491705858838316866L;

    private GameUser attacker;
    private GameUser defender;
    private SoldierUnit[] troopsAttacker;
    private DefenceManager defend;
    private LocalDateTime startTime;
    private int durationSeconds;
    protected boolean ambush;
    private boolean completed;
    private UserSubMap defenderMap;
    private final AttackType attackType;
    private MyLinkedList<BattleEvent> replayLog;
    private BattleShip attackerBattleShip;
    // Battle tuning (defaults are the original values; balance.properties can change them without recompiling).
    /** Every further row of the formation hits a little weaker: power * efficiency^row. */
    static double rowEfficiency() {
        return com.yourname.got.logic.Balance.BalanceConfig.number("battle.row.efficiency", 0.9, 0.1, 1.0);
    }
    /** Attack multiplier an available hero gives to his army. */
    public static double heroAttackBuff() {
        return com.yourname.got.logic.Balance.BalanceConfig.number("battle.hero.attack.buff", 1.1, 1.0, 3.0);
    }
    /** Share of its power the garrison keeps when it is surprised by an ambush. */
    static double ambushDefenseFactor() {
        return com.yourname.got.logic.Balance.BalanceConfig.number("battle.ambush.defense.factor", 0.5, 0.0, 1.0);
    }
    static int winterfellHealthPercent() {
        return com.yourname.got.logic.Balance.BalanceConfig.integer("battle.winterfell.health.percent", 10, 0, 90);
    }
    static int eyrieAttackPercent() {
        return com.yourname.got.logic.Balance.BalanceConfig.integer("battle.eyrie.attack.percent", 15, 0, 90);
    }
    public static int winterfellHealthPercentForDisplay() { return winterfellHealthPercent(); }
    public static int eyrieAttackPercentForDisplay() { return eyrieAttackPercent(); }

    // --- افزودنی‌های جدید برای قوانین بازی ---
    private boolean isConquest; // قانون 2و3: آیا حمله با هیرو است؟
    private boolean heroParticipated; // آیا هیرو در نبرد حضور دارد؟
    private boolean castleDestroyed = false; // برای بررسی شرط حذف
    // ---------------------------------------

    // Loot tracking
    private int totalWoodLoot = 0;
    private int totalStoneLoot = 0;
    private int totalFoodLoot = 0;
    private int totalCoinLoot = 0;

    // Battle outcomes
    // Attack power of every attacker soldier before any battle buff/debuff (hero buff, Eyrie malus).
    // Used to undo those temporary effects once the battle is over. Battles run atomically, so it is not saved.
    private transient java.util.IdentityHashMap<com.yourname.got.logic.model.Army.Soldier, Integer> originalAttackPower;
    private boolean troopsReturned = false;
    private boolean soldiersDefeated = false;
    private boolean complexBreached = false;
    private boolean allBuildingsDestroyed = false;

    public Mission(GameUser attacker, GameUser defender, SoldierUnit[] troops, int durationSeconds, AttackType attackType) {
        this.attacker = attacker;
        this.defender = defender;
        this.troopsAttacker = troops;
        this.startTime = com.yourname.got.logic.util.GameClock.nowDateTime();
        this.durationSeconds = durationSeconds;
        this.completed = false;
        this.ambush = true;
        this.replayLog = new MyLinkedList<>();
        this.attackType = attackType;

        if (defender != null) {
            defender.setInFight(true);
            if (defender.getKingdom() != null) {
                this.defenderMap = defender.getKingdom().getUserMap();
                this.defend = defender.getKingdom().getArmyManager().getDefenceManager();
            }
        }

        if (attackType == AttackType.SEA) {
            this.attackerBattleShip = attacker.getKingdom().getBattleShip();
        } else {
            this.attackerBattleShip = null;
        }

        checkAmbushStatus();

        if (this.attackType != AttackType.WHITEWALKER) {
            setupAttackPath();
        }

        // ... (کدهای قبلی سازنده بدون تغییر)

        // --- تغییر: تعیین نوع حمله بر اساس حضور هیرو (قانون ۳) ---
        // White Walker missions have no attacker kingdom; this line used to throw for them, so no White Walker
        // attack was ever created (the error was swallowed by WhiteWalkerManager).
        Hero h = (attacker != null && attacker.getKingdom() != null) ? attacker.getKingdom().getHero() : null;
        if (h != null && h.isAvailable()) {
            this.isConquest = true;
            this.heroParticipated = true;
            GameLog.info("Mission Type: CONQUEST (Hero Present)");
        } else {
            this.isConquest = false;
            this.heroParticipated = false;
            GameLog.info("Mission Type: RAID (No Hero)");
        }
        // -------------------------------------------------------
    }

    private void setupAttackPath() {
        if (defender == null || defender.getKingdom() == null) return;
        Building entryPoint = defend.getDefenseComplex().getPrimaryTargetFor(this.attackType);
        if (entryPoint != null) {
            GameLog.info("DEBUG: Entry point found: " + entryPoint.getName());
        } else {
            GameLog.error("WARNING: No valid entry point found!");
        }
    }

    private void checkAmbushStatus() {
        if (defender != null && defender.getKingdom() != null && defender.getKingdom().hasSpy()) {
            this.ambush = false;
            GameLog.info("Defender's spy detected the attack! Ambush cancelled.");

            // پیدا کردن یگان جاسوس‌ها
            SoldierUnit spyUnit = defender.getKingdom().getArmyManager().getDefenceManager().findUnitInDefenders(com.yourname.got.logic.enums.SoldierType.SPY);
            if (spyUnit != null && spyUnit.getCount() > 0) {
                // حذف فقط "یک" جاسوس از یگان به جای حذف کل یگان
                com.yourname.got.logic.model.Army.Soldier spyToRemove = spyUnit.getSoldiers().getHead().data;
                spyUnit.removeSoldier(spyToRemove);

                // اگر تعداد صفر شد، کل یگان را از لیست مدافعان پاک کن
                if (spyUnit.getCount() == 0) {
                    defender.getKingdom().getArmyManager().getDefenceManager().getDefenders().remove(spyUnit);
                }
                // the spy is gone from the whole army too (the "Total Soldiers" number is read from there)
                defender.getKingdom().getArmyManager().reconcileAllSoldiers();
            }
        } else {
            this.ambush = true;
        }
    }

    public MyLinkedList<BattleEvent> getReplayLog() {
        if (this.replayLog == null) {
            this.replayLog = new MyLinkedList<>();
        }
        return this.replayLog;
    }

    public boolean isReadyToAttack() {
        if (startTime == null) return false;
        return Duration.between(startTime, com.yourname.got.logic.util.GameClock.nowDateTime()).getSeconds() >= durationSeconds;
    }

    public void checkMissionTime() {
        if (startTime == null) return;
        long elapsedSeconds = Duration.between(startTime, com.yourname.got.logic.util.GameClock.nowDateTime()).getSeconds();
        if (elapsedSeconds >= durationSeconds) {
            GameLog.info("DEBUG: Mission duration passed.");
        }
    }

    public Boolean startAttack() {
        checkMissionTime();
        if (!isReadyToAttack()) {
            GameLog.info("Attack not ready yet.");
            return false;
        }
        try {

            if (!validateAndUpdateParticipants()) {
                markCompleted();
                return true;
            }

            GameLog.info("___Attack started!___");
            getReplayLog().add(new EventTextLog("Battle Started!"));
            snapshotAttackPower();

            // 1. Sea Attack Initial Bombardment
            if (this.attackType == AttackType.SEA && this.attackerBattleShip != null) {
                getReplayLog().add(new EventTextLog("Warship initiates bombardment!"));
                Building coastalTarget = defend.getDefenseComplex().getPrimaryTargetFor(AttackType.SEA);

                if (coastalTarget != null && !coastalTarget.isDestroyed()) {
                    int shipPower = this.attackerBattleShip.attackPower;
                    coastalTarget.takeDamage(shipPower);
                    getReplayLog().add(new EventTextLog("Ship hits " + coastalTarget.getName() + " for " + shipPower + " dmg."));

                    if (coastalTarget.isDestroyed()) {
                        getReplayLog().add(new EventTextLog(coastalTarget.getName() + " destroyed by ship bombardment!"));
                    }
                }
            }

            // --- تغییر: اعمال باف هیرو (اصلاح شده) ---
            if (isConquest && heroParticipated) {
                Hero h = attacker.getKingdom().getHero();
                getReplayLog().add(new EventTextLog("Hero " + h.getName() + " leads the army!"));

                // استفاده از متد جدیدی که در SoldierUnit ساختیم
                for (SoldierUnit unit : troopsAttacker) {
                    if (unit != null) {
                        unit.applyAttackBuff(heroAttackBuff()); // افزایش قدرت (پیش‌فرض ۱۰ درصد)
                    }
                }
            }
            // ---------------------------------------
            // 2. Apply Environment Effects
            applyInitialBattleEffects();
            addBattleSetupEvent();
            addArmyState("Battle start", null, 0);

            // 3. Execute Battle Scenario
            if (this.ambush) {
                GameLog.info("--- Ambush Attack ---");
                getReplayLog().add(new EventTextLog("Ambush Attack! Defenders are surprised."));
                ambushAttackScenario();
            } else {
                GameLog.info("--- Direct Attack ---");
                getReplayLog().add(new EventTextLog("Direct Attack! Defenders are ready."));
                directAttackScenario();
            }

            // --- تغییر: بررسی شرط حذف در پایان نبرد (قانون ۲) ---
            // حذف فقط زمانی رخ می‌دهد که: حمله Conquest باشد + قلعه نابود شده باشد + هیروی مدافع نباشد
            boolean defenderHeroDefeated = (defender.getKingdom().getHero() == null || !defender.getKingdom().getHero().isAvailable() || defender.getKingdom().getHero().getHealth() <= 0);

            if (this.isConquest && this.castleDestroyed && defenderHeroDefeated) {
                GameLog.info("⚠️ PLAYER ELIMINATED: " + defender.getUsername());
                getReplayLog().add(new EventTextLog("⚖️ ELIMINATION: Criteria met. Kingdom Fallen."));
                attacker.getGame().handlePlayerDefeat(defender);
            }
            // ----------------------------------------------------

            // 4. Finalize
            markCompleted();
            addFinalArmyState();
            getReplayLog().add(new EventTextLog("Battle Finished."));

            int stars = calculateStars();
            GameLog.info("Final Result: " + stars + " Stars.");

            // 5. Logging and Replay Saving
            String replayFilePath = BattleLogger.saveReplayLog(getReplayLog(), getAttacker().getGame(), this);
            String mainLogFile = getAttacker().getGame().getBATTLE_LOG_FILE();

            BattleLogger.logBattle(
                this, stars, mainLogFile, replayFilePath,
                totalWoodLoot, totalStoneLoot, totalFoodLoot, totalCoinLoot
            );

            // 6. Return Troops and Clean up
            GameLog.info("\n--- Processing Battle Results ---");

            restoreBuffedAttackPower();
            returnTroopsAndCleanup();
        }catch (Exception e) {
            e.printStackTrace();
            getReplayLog().add(new EventTextLog("CRITICAL ERROR: Battle aborted."));
            // Never lose the army or leave the mission / hero stuck because of an error.
            try {
                markCompleted();
                restoreBuffedAttackPower();
                returnTroopsAndCleanup();
                if (defender != null && defender.getKingdom() != null && defender.getKingdom().getHero() != null) {
                    defender.getKingdom().getHero().release();
                }
            } catch (Exception cleanupError) {
                cleanupError.printStackTrace();
            }
        }

        displayLootSummary();
        return true;
    }

    /** Remembers the attack power of every attacking soldier before buffs/debuffs are applied. */
    private void snapshotAttackPower() {
        originalAttackPower = new java.util.IdentityHashMap<>();
        if (troopsAttacker == null) return;
        for (SoldierUnit unit : troopsAttacker) {
            if (unit == null || unit.getSoldiers() == null) continue;
            for (com.yourname.got.logic.model.Army.Soldier s : unit.getSoldiers()) {
                if (s != null) originalAttackPower.put(s, s.getAttackPower());
            }
        }
    }

    /** Hero buff and kingdom maluses only last for the battle: give survivors their normal power back. */
    private void restoreBuffedAttackPower() {
        if (originalAttackPower == null || troopsAttacker == null) return;
        for (SoldierUnit unit : troopsAttacker) {
            if (unit == null || unit.getSoldiers() == null) continue;
            for (com.yourname.got.logic.model.Army.Soldier s : unit.getSoldiers()) {
                Integer original = (s == null) ? null : originalAttackPower.get(s);
                if (original != null) s.setAttackPower(original);
            }
        }
        originalAttackPower = null;
    }

    /** Sends the survivors home, rebuilds both armies and frees the rented ship. Runs only once. */
    private void returnTroopsAndCleanup() {
        if (troopsReturned) return;
        troopsReturned = true;

        GameLog.info("\n--- Processing Battle Results ---");

        // Return surviving attackers
        attacker.getKingdom().getArmyManager().returnSurvivorsToDefence(this.troopsAttacker);

        // Reconcile armies (clean up dead units)
        attacker.getKingdom().getArmyManager().reconcileAllSoldiers();
        defender.getKingdom().getArmyManager().reconcileAllSoldiers();

        // After the battle the wounded recover in the camps (nothing healed soldiers before, so every fight,
        // the Winterfell -10% HP and the terrain penalty permanently weakened the army).
        attacker.getKingdom().getArmyManager().healAllSoldiers();
        defender.getKingdom().getArmyManager().healAllSoldiers();

        // Ship cleanup
        attacker.getKingdom().removeRentedShip();
        BattleShip finalShip = attacker.getKingdom().getBattleShip();
        if (finalShip != null) {
            finalShip.setAvailable(true);
            GameLog.info("BattleShip returned and is available.");
        }
    }

    private void ambushAttackScenario() {
        // Phase 1: Breach Defense Complex
        getReplayLog().add(new EventTextLog("Phase 1: Breaching Defenses..."));
        if (defend.getDefenseComplex() != null && !defend.getDefenseComplex().isDestroyed(this.attackType)) {
            if (!attackDefenseComplex()) {
                getReplayLog().add(new EventTextLog("Defense Complex held. Attack repelled."));
                return;
            }
        }
        this.complexBreached = true;

        // Phase 2: Fight Soldiers (Surprise)
        getReplayLog().add(new EventTextLog("Phase 2: Engaging Garrison (Ambush)..."));
        if (getOverallSoldierCount(defend.getDefenders()) > 0) {
            // رفع باگ: خروج امن اگر نیروها نتوانند پیروز شوند
            if (!soldierVsSoldierCombat(true)) {
                getReplayLog().add(new EventTextLog("Attacking army defeated or stalemated by garrison."));
                return;
            }
        }
        this.soldiersDefeated = true;

        // Phase 3: Pillage
        getReplayLog().add(new EventTextLog("Phase 3: Pillaging Kingdom..."));
        advanceThroughDefenses();
    }

    private void directAttackScenario() {
        // Phase 1: Fight Soldiers (Prepared)
        getReplayLog().add(new EventTextLog("Phase 1: Engaging Garrison..."));
        if (getOverallSoldierCount(defend.getDefenders()) > 0) {
            // رفع باگ: خروج امن
            if (!soldierVsSoldierCombat(false)) {
                getReplayLog().add(new EventTextLog("Attacking army defeated or stalemated by garrison."));
                return;
            }
        }
        this.soldiersDefeated = true;

        // Phase 2: Breach Defense Complex
        getReplayLog().add(new EventTextLog("Phase 2: Breaching Defenses..."));
        if (defend.getDefenseComplex() != null && !defend.getDefenseComplex().isDestroyed(this.attackType)) {
            if (!attackDefenseComplex()) {
                getReplayLog().add(new EventTextLog("Defense Complex held. Attack repelled."));
                return;
            }
        }
        this.complexBreached = true;

        // Phase 3: Pillage
        getReplayLog().add(new EventTextLog("Phase 3: Pillaging Kingdom..."));
        advanceThroughDefenses();
    }

    private boolean attackDefenseComplex() {
        DefenseComplex complex = defend.getDefenseComplex();
        SoldierUnit wallArcherUnit = complex.getDefensiveArchers();

        int round = 0;
        final int MAX_ROUNDS = 50; // ** اصلاح: محدودیت راند برای محاصره **

        while (getOverallSoldierCount(troopsAttacker) > 0 &&
            (complex.getTotalHealth(this.attackType) > 0 || (wallArcherUnit != null && wallArcherUnit.getCount() > 0))) {

            // ** اصلاح: خروج اضطراری **
            if (round++ > MAX_ROUNDS) {
                getReplayLog().add(new EventTextLog("Siege stalled. Attackers pull back."));
                break;
            }

            int attackerArchersAP = 0;
            int attackerMeleeAP = 0;
            int currentRow = 0;

            for (SoldierUnit unit : troopsAttacker) {
                if (unit == null || unit.getCount() <= 0) continue;
                double power = unit.getTotalAttackPower() * Math.pow(rowEfficiency(), currentRow++);
                if (unit.getType() == SoldierType.ARCHER) attackerArchersAP += power;
                else attackerMeleeAP += power;
            }

            // ** اصلاح: تضمین حداقل آسیب **
            if (attackerArchersAP == 0 && getArcherUnits(troopsAttacker).length > 0) attackerArchersAP = 1;
            if (attackerMeleeAP == 0 && getMeleeUnits(troopsAttacker).length > 0) attackerMeleeAP = 1;

            int wallArchersAP = (wallArcherUnit != null) ? wallArcherUnit.getTotalAttackPower() : 0;

            getReplayLog().add(new EventRoundUpdate("Gate Assault Round " + round, getOverallHealth(troopsAttacker), complex.getTotalHealth(this.attackType)));

            // اعمال آسیب به دیوار/دروازه
            double sturdiness = researchOf(defender, com.yourname.got.logic.research.Effect.STRUCTURE);
            int meleeVsWall = sturdiness > 1.0 ? (int) Math.ceil(attackerMeleeAP / sturdiness) : attackerMeleeAP;
            int allVsWall = sturdiness > 1.0 ? (int) Math.ceil((attackerMeleeAP + attackerArchersAP) / sturdiness) : attackerMeleeAP + attackerArchersAP;
            if (wallArcherUnit != null && wallArcherUnit.getCount() > 0) {
                if (attackerArchersAP > 0) wallArcherUnit.getTotalDamage(attackerArchersAP);
                if (attackerMeleeAP > 0) complex.applyDamage(this.attackType, meleeVsWall);
            } else {
                complex.applyDamage(this.attackType, allVsWall);
            }

            // آسیب مدافعان دیوار به مهاجم
            if (wallArchersAP > 0) {
                applyDamageToUnits(troopsAttacker, wallArchersAP);
            }

            addStrike(true, "MELEE", attackerMeleeAP, null);
            addStrike(true, "ARCHER", attackerArchersAP, null);
            addStrike(false, "WALL_ARCHERS", wallArchersAP, null);
            addArmyState("Gate assault, round " + round, "Gate / walls", complex.getTotalHealth(this.attackType));
        }

        return complex.getTotalHealth(this.attackType) <= 0 && (wallArcherUnit == null || wallArcherUnit.getCount() <= 0);
    }
    protected boolean soldierVsSoldierCombat(boolean isSurprise) {
        MyLinkedList<SoldierUnit> defenderUnits = defend.getDefenders();
        // اگر مدافعی نیست، پیروزی سریع
        if (defenderUnits == null || defenderUnits.isEmpty()) return true;

        int round = 0;
        // ** اصلاح ۱: محدودیت تعداد راند برای جلوگیری از گیر کردن **
        final int MAX_ROUNDS = 100;

        while (getOverallSoldierCount(troopsAttacker) > 0 && getOverallSoldierCount(defenderUnits) > 0) {

            // ** اصلاح ۲: خروج اضطراری اگر جنگ طولانی شد **
            if (round++ > MAX_ROUNDS) {
                getReplayLog().add(new EventTextLog("⚠️ Battle stalemate! Forces disengage due to exhaustion."));
                GameLog.info("Battle Loop Broken: Max rounds reached.");
                break;
            }

            int attackerAP = Math.max(1, calculateRowBasedAttackPower(troopsAttacker));            // ** اصلاح ۳: تضمین حداقل ۱ واحد آسیب برای پیشبرد جنگ **
            int defenderAP = calculateTotalAttackPower(defenderUnits);
            if (isSurprise) defenderAP = (int)(defenderAP * ambushDefenseFactor()); // تضعیف در کمین            if (defenderAP <= 0) defenderAP = 1;
            defenderAP = Math.max(1, defenderAP);

            // قانون ۵: هیرو آسیب می‌بیند
            if (isConquest && heroParticipated) {
                // شانس ۱۰ درصدی برخورد تیر به هیرو
                if (new Random().nextInt(100) < 10) {
                    attacker.getKingdom().getHero().takeDamage(defenderAP / 10);
                    if (attacker.getKingdom().getHero().getHealth() <= 0) {
                        heroParticipated = false;
                        getReplayLog().add(new EventTextLog("Attacker Hero Fallen! Army morale broken."));
                        attackerAP = (int)(attackerAP * 0.7); // افت روحیه
                    }
                }
            }
            // ثبت لاگ
            getReplayLog().add(new EventTextLog("Round " + round + ": ATK Power " + attackerAP + " vs DEF Power " + defenderAP));

            // اعمال آسیب
            applyDamageToUnits(defenderUnits, attackerAP);
            applyDamageToUnits(troopsAttacker, defenderAP);

            addStrike(true, "ARMY", attackerAP, null);
            addStrike(false, "GARRISON", defenderAP, null);
            addArmyState("Garrison fight, round " + round, null, 0);
            // آپدیت نوار سلامتی در ریپلای
            getReplayLog().add(new EventRoundUpdate("Troop Clash", getOverallHealth(troopsAttacker), getOverallHealth(defenderUnits)));
        }

        // A stalemate (round limit reached with defenders still alive) is NOT a victory:
        // the attackers only win if they are alive AND the garrison is gone.
        return getOverallSoldierCount(troopsAttacker) > 0 && getOverallSoldierCount(defenderUnits) == 0;
    }

    private void advanceThroughDefenses() {
        Building entry = defend.getDefenseComplex().getPrimaryTargetFor(this.attackType);
        if (entry == null) {
            GameLog.info("No entry point found for advance.");
            getReplayLog().add(new EventTextLog("There is no way in for this kind of attack. The army turns back."));
            return;
        }

        moveArmyTo(entry, "Through the gate");

        Position currentPos = entry.getPosition();
        java.util.Set<Building> abandoned = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int maxGlobalAdvancements = 100; // محدودکننده سطح بالا برای جلوگیری از حلقه بی‌نهایت

        while (getOverallSoldierCount(troopsAttacker) > 0 && maxGlobalAdvancements-- > 0) {
            // رفع باگ گیر کردن: اگر قدرت مهاجم صفر شده باشد و مدافعی نباشد که بکشدش، خارج شو
            if (calculateRowBasedAttackPower(troopsAttacker) <= 0) {
                getReplayLog().add(new EventTextLog("Attacking forces are exhausted and cannot deal damage. Retreating."));
                break;
            }

            Building target = findNextTarget(currentPos, abandoned);
            if (target == null) {
                if (abandoned.isEmpty()) {
                    this.allBuildingsDestroyed = true;
                    getReplayLog().add(new EventTextLog("All buildings destroyed!"));
                } else {
                    getReplayLog().add(new EventTextLog("The attackers cannot break the remaining buildings. Retreating."));
                }
                break;
            }

            getReplayLog().add(new EventTextLog("Advancing to " + target.getName()));
            addFocusEvent(target);
            moveArmyTo(target, "Advancing to " + target.getName());

            if (target instanceof Castle) {
                if (!isConquest) {
                    getReplayLog().add(new EventTextLog("Raid Limit: Cannot attack Castle without Hero. Looting area..."));
                    break; // پایان حمله چون هدف اصلی (قلعه) در دسترس نیست
                }
                handleCastleAssault((Castle) target);
                break;
            }

            attackNormalBuilding(target, currentPos);
            if (target.isDestroyed()) {
                currentPos = target.getPosition();
            } else {
                // Not destroyed in time: do not walk back to the very same building again and again
                // (that produced 100 identical "Advancing to ... / Could not destroy ..." lines).
                abandoned.add(target);
            }
        }
    }

    private void attackNormalBuilding(Building targetBuilding, Position attackerPosition) {
        int round = 0;
        final int MAX_ROUNDS = 20; // ** اصلاح: محدودیت برای هر ساختمان **

        while (!targetBuilding.isDestroyed() && targetBuilding.getHealth() > 0 && getOverallSoldierCount(troopsAttacker) > 0) {

            // ** اصلاح: خروج اضطراری **
            if (round++ > MAX_ROUNDS) {
                getReplayLog().add(new EventTextLog("Could not destroy " + targetBuilding.getName() + " in time. Moving on."));
                break;
            }

            int damage = calculateRowBasedAttackPower(troopsAttacker);
            // ** اصلاح: حداقل آسیب ۵ برای تخریب **
            if (damage <= 0) damage = 5;

            TerrainEffect effect = getTerrainEffect(attackerPosition);
            damage = (int) (damage * effect.getAttackModifier());

            // The terrain's health penalty used to be applied in EVERY round (up to 20 times in a row,
            // compounding). It now hits the attackers once per attacked building.
            if (round == 1 && effect.getHealthReductionPercentage() > 0) {
                for(SoldierUnit u : troopsAttacker) if(u!=null) u.applyHealthReductionPercentage(effect.getHealthReductionPercentage());
            }

            // "Masonry" / "Iron Gates": the defender's buildings take less damage.
            double sturdiness = researchOf(defender, com.yourname.got.logic.research.Effect.STRUCTURE);
            targetBuilding.takeDamage(sturdiness > 1.0 ? Math.max(1, (int) Math.ceil(damage / sturdiness)) : damage);

            // آسیب برج‌های دفاعی
            int towerDamage = calculateTowerDamage(attackerPosition);
            if (towerDamage > 0) {
                applyDamageToUnits(troopsAttacker, towerDamage);
            }

            addStrike(true, "MELEE", damage, targetBuilding);
            addStrike(false, "TOWER", towerDamage, null);
            addArmyState("Attacking " + targetBuilding.getName(), targetBuilding.getName(), targetBuilding.getHealth());
        }

        if (targetBuilding.getHealth() <= 0 && !targetBuilding.isDestroyed()) {
            getReplayLog().add(new EventTextLog(targetBuilding.getName() + " destroyed!"));
            processLoot(targetBuilding); // takes the loot and marks the building as destroyed
        }
    }

    private void handleCastleAssault(Castle castle) {
        Hero defHero = defender.getKingdom().getHero();
        Hero atkHero = attacker.getKingdom().getHero();

        // --- تغییر: منطق دوئل (قانون ۱۵) ---
        if (defHero != null && defHero.isAvailable() && isConquest && heroParticipated) {
            getReplayLog().add(new EventTextLog(">>> HERO DUEL INITIATED at Castle Gates <<<"));

            // محاسبه برنده دوئل
            int atkPower = atkHero.getAttackBonus() + new Random().nextInt(50);
            int defPower = defHero.getDefenseBonus() + new Random().nextInt(50);
            boolean atkWon = atkPower >= defPower;

            getReplayLog().add(new EventHeroDuel(atkHero.getName(), defHero.getName(), atkWon));

            if (atkWon) {
                getReplayLog().add(new EventTextLog("Attacker Hero Won! Castle Defenses collapsed."));
                defHero.setHealth(0); // کشتن هیروی مدافع
                castle.destroy();
                this.castleDestroyed = true;
                addDestroyedEvent(castle, null, 0);
            } else {
                getReplayLog().add(new EventTextLog("Defender Hero Won! Attack Repelled."));
                atkHero.setHealth(0); // کشتن هیروی مهاجم
                this.heroParticipated = false;
                applyDamageToUnits(troopsAttacker, 9999999); // نابودی ارتش مهاجم (بدون هیرو فرار نمی‌کنند)
            }
        }
        // حالت عادی (بدون دوئل)
        else if (defHero == null || !defHero.isAvailable()) {
            getReplayLog().add(new EventTextLog("Castle Undefended by Hero. Breaching..."));
            castle.destroy();
            this.castleDestroyed = true;
                addDestroyedEvent(castle, null, 0);
        } else {
            // حالت خاص: مدافع هیرو دارد ولی مهاجم ندارد (که طبق لاجیک Raid نباید به اینجا برسد، اما محض اطمینان)
            getReplayLog().add(new EventTextLog("Defender Hero repelled the army easily."));
            applyDamageToUnits(troopsAttacker, 9999999);
        }
    }

    public boolean soldierVsSoldierCombatAdvanced() {
        if (troopsAttacker == null || troopsAttacker.length == 0) return false;

        Kingdom k = (defender != null) ? defender.getKingdom() : null;

        MyLinkedList<SoldierUnit> defenders = null;
        if (k != null) {
            try {
                defenders = k.getArmyManager().getDefenceManager().getDefenders();
            } catch (Throwable ignored) {
            }
        }

        if (defenders == null || defenders.getSize() == 0) return true;

        final boolean isWhiteWalkerFight = (this.attackType == AttackType.WHITEWALKER);

        if (isWhiteWalkerFight && k != null) {
            try {
                int dg = k.getDragonGlass();
                if (dg > 0) k.equipSoldiersWithDragonGlass(dg);
            } catch (Throwable ignored) {
            }
        }

        int heroAttackBonus = 0;
        int heroDefenseBonus = 0;
        if (k != null && k.getHero() != null && k.getHero().isAvailable() && k.getHero().getHealth() > 0) {
            heroAttackBonus = k.getHero().getAttackBonus();
            heroDefenseBonus = k.getHero().getDefenseBonus();
            k.getHero().markBusy();
            GameLog.info("🦸 قهرمان [" + k.getHero().getName() + "] در نبرد فعال شد! (+" +
                heroAttackBonus + " ATK, +" + heroDefenseBonus + " DEF)");
        }

        Random rng = new Random();
        int round = 0;
        final int MAX_ROUNDS = 10000;

        while (round++ < MAX_ROUNDS) {
            long atkPower = 0L;
            for (int i = 0; i < troopsAttacker.length; i++) {
                SoldierUnit su = troopsAttacker[i];
                if (su == null) continue;
                int cnt = su.getCount();
                if (cnt <= 0) continue;
                atkPower += su.getTotalAttackPower();
            }

            long defPower = 0L;
            Node<SoldierUnit> cur = defenders.getHead();
            while (cur != null) {
                SoldierUnit du = cur.data;
                if (du != null && du.getCount() > 0) {
                    if (isWhiteWalkerFight) defPower += du.getAdjustedAttackPowerAgainstWhiteWalkers();
                    else defPower += du.getTotalAttackPower();
                }
                cur = cur.next;
            }
            // The defending hero helps the defenders (both bonuses), never the attackers.
            defPower += heroAttackBonus + heroDefenseBonus;

            if (atkPower <= 0L) {
                if (k != null && k.getHero() != null) k.getHero().release();
                return false;
            }
            if (defPower <= 0L) {
                if (k != null && k.getHero() != null) k.getHero().release();
                return true;
            }

            if (isWhiteWalkerFight && (round == 1 || round % 2 == 0) && round <= 120) {
                // the replay of the Long Night shows both armies shrinking round by round
                getReplayLog().add(new EventTextLog("Round " + round + ": the dead strike with " + atkPower
                    + " power, your army answers with " + defPower + "."));
                addArmyState(round == 1 ? "The dead arrive" : "Round " + round, null, 0);
            }

            long damageToDef = (long) (atkPower * (0.6 + 0.2 * rng.nextDouble()));
            long damageToAtk = (long) (defPower * (0.6 + 0.2 * rng.nextDouble()));

            long pending = damageToDef;
            Node<SoldierUnit> dcur = defenders.getHead();
            while (dcur != null && pending > 0) {
                SoldierUnit du = dcur.data;
                if (du != null && du.getCount() > 0) {
                    pending = du.getTotalDamage((int) Math.min(Integer.MAX_VALUE, pending));
                }
                dcur = dcur.next;
            }

            long pendA = damageToAtk;
            for (int i = 0; i < troopsAttacker.length && pendA > 0; i++) {
                SoldierUnit au = troopsAttacker[i];
                if (au == null || au.getCount() <= 0) continue;
                pendA = au.getTotalDamage((int) Math.min(Integer.MAX_VALUE, pendA));
            }

            boolean anyDefLeft = false;
            dcur = defenders.getHead();
            while (dcur != null) {
                SoldierUnit du2 = dcur.data;
                if (du2 != null && du2.getCount() > 0) {
                    anyDefLeft = true;
                    break;
                }
                dcur = dcur.next;
            }
            boolean anyAtkLeft = false;
            for (int i = 0; i < troopsAttacker.length; i++) {
                SoldierUnit au2 = troopsAttacker[i];
                if (au2 != null && au2.getCount() > 0) {
                    anyAtkLeft = true;
                    break;
                }
            }

            if (!anyAtkLeft) {
                if (k != null && k.getHero() != null) k.getHero().release();
                return false;
            }
            if (!anyDefLeft) {
                if (k != null && k.getHero() != null) k.getHero().release();
                return true;
            }
        }

        int leftAtk = 0;
        for (int i = 0; i < troopsAttacker.length; i++) {
            SoldierUnit su = troopsAttacker[i];
            if (su != null) leftAtk += su.getCount();
        }
        int leftDef = 0;
        Node<SoldierUnit> cur2 = defenders.getHead();
        while (cur2 != null) {
            SoldierUnit du = cur2.data;
            if (du != null) leftDef += du.getCount();
            cur2 = cur2.next;
        }

        if (k != null && k.getHero() != null) k.getHero().release();
        return leftAtk > leftDef;
    }

    private Building findNextTarget(Position currentPos, java.util.Set<Building> abandoned) {
        Building closest = null;
        int minDist = Integer.MAX_VALUE;

        for (Building b : defender.getKingdom().getBuildings()) {
            if (b != null && !b.isDestroyed() && !(b instanceof Castle) && !isDefenseStructure(b) && !abandoned.contains(b)) {
                int dist = calculateDistance(currentPos, b.getPosition());
                if (dist < minDist) {
                    minDist = dist;
                    closest = b;
                }
            }
        }

        if (closest == null && abandoned.isEmpty()) { // go for the castle only after every building fell
            Building castle = defender.getKingdom().getCastle();
            if (castle != null && !castle.isDestroyed()) return castle;
        }
        return closest;
    }

    private boolean isDefenseStructure(Building b) {
        return b instanceof Gate || b instanceof WallsOfGate || b instanceof Port;
    }

    /** Local (x, y) of a building inside the defender's kingdom area, or null if it has no position. */
    private int[] localTile(Building b) {
        if (b == null || b.getPosition() == null || defender == null || defender.getKingdom().getUserMap() == null) return null;
        Position p = defender.getKingdom().getUserMap().globalToLocal(b.getPosition());
        return new int[]{p.getX(), p.getY()};
    }

    /** Structured snapshot of the defender's buildings for the visual replay. */
    private void addBattleSetupEvent() {
        com.yourname.got.logic.util.EventBattleSetup setup = new com.yourname.got.logic.util.EventBattleSetup();
        for (Building b : defender.getKingdom().getBuildings()) {
            if (b == null || b.isDestroyed() || isDefenseStructure(b)) continue;
            int[] at = localTile(b);
            if (at == null) continue;
            setup.pieces.add(new com.yourname.got.logic.util.EventBattleSetup.Piece(b.getName(), b.getLevel(), at[0], at[1]));
        }
        getReplayLog().add(setup);
    }

    // ---- Extra replay detail: armies, soldiers, movement, blows. None of it may ever break a battle. ----
    private int[] armyTile = null; // where the attacking army stands in the defender's kingdom (local x, y)

    private com.yourname.got.logic.util.EventArmyState addArmyState(String label, String structureName, long structureHealth) {
        try {
            com.yourname.got.logic.util.EventArmyState st = new com.yourname.got.logic.util.EventArmyState(label);
            if (troopsAttacker != null) {
                for (SoldierUnit u : troopsAttacker) {
                    if (u != null && u.getCount() > 0) {
                        st.attackers.add(new com.yourname.got.logic.util.EventArmyState.Unit(u.getType().name(), u.getCount(), u.getTotalHealth()));
                    }
                }
            }
            if (defend != null && defend.getDefenders() != null) {
                for (SoldierUnit u : defend.getDefenders()) {
                    if (u != null && u.getCount() > 0) {
                        st.defenders.add(new com.yourname.got.logic.util.EventArmyState.Unit(u.getType().name(), u.getCount(), u.getTotalHealth()));
                    }
                }
            }
            if (defend != null && defend.getDefenseComplex() != null) {
                SoldierUnit wall = defend.getDefenseComplex().getDefensiveArchers();
                if (wall != null && wall.getCount() > 0) {
                    st.defenders.add(new com.yourname.got.logic.util.EventArmyState.Unit("WALL ARCHERS", wall.getCount(), wall.getTotalHealth()));
                }
            }
            if (attacker != null && isConquest && heroParticipated && attacker.getKingdom().getHero() != null) {
                st.heroName = attacker.getKingdom().getHero().getName();
                st.heroHealth = attacker.getKingdom().getHero().getHealth();
            }
            st.structureName = structureName;
            st.structureHealth = Math.max(0, structureHealth);
            getReplayLog().add(st);
            return st;
        } catch (RuntimeException e) {
            GameLog.error("Replay detail (army state) skipped: " + e);
            return null;
        }
    }

    /** The picture at the very end of the battle, marked with who won, so the replay's health bars end truthfully. */
    private void addFinalArmyState() {
        com.yourname.got.logic.util.EventArmyState st = addArmyState("Battle finished", null, 0);
        if (st == null) return;
        boolean attackersAlive = false;
        if (troopsAttacker != null) {
            for (SoldierUnit u : troopsAttacker) if (u != null && u.getCount() > 0) { attackersAlive = true; break; }
        }
        if (this.castleDestroyed) st.outcome = 1;
        else if (!attackersAlive) st.outcome = 2;
    }

    private void addStrike(boolean byAttacker, String kind, long amount, Building target) {
        try {
            if (amount <= 0) return;
            int[] at = (target == null) ? null : localTile(target);
            getReplayLog().add(new com.yourname.got.logic.util.EventStrike(byAttacker, kind, amount,
                at == null ? -1 : at[0], at == null ? -1 : at[1]));
        } catch (RuntimeException e) {
            GameLog.error("Replay detail (strike) skipped: " + e);
        }
    }

    private void moveArmyTo(Building target, String note) {
        try {
            int[] to = localTile(target);
            if (to == null) return;
            int fx = armyTile == null ? -1 : armyTile[0];
            int fy = armyTile == null ? -1 : armyTile[1];
            getReplayLog().add(new com.yourname.got.logic.util.EventArmyMove(fx, fy, to[0], to[1], note));
            armyTile = to;
        } catch (RuntimeException e) {
            GameLog.error("Replay detail (movement) skipped: " + e);
        }
    }

    private void addFocusEvent(Building b) {
        int[] at = localTile(b);
        if (at != null) {
            getReplayLog().add(new com.yourname.got.logic.util.EventBuildingFocus(b.getName(), b.getLevel(), at[0], at[1]));
        }
    }

    private void addDestroyedEvent(Building b, String lootType, int lootAmount) {
        int[] at = localTile(b);
        if (at != null) {
            getReplayLog().add(new com.yourname.got.logic.util.EventBuildingDestroyed(
                b.getName(), b.getLevel(), at[0], at[1], lootType, lootAmount));
        }
    }

    private void processLoot(Building b) {
        int loot = defender.getKingdom().processBuildingDestruction(b, attacker.getKingdom());
        addDestroyedEvent(b, (loot > 0 && b instanceof Storage) ? ((Storage) b).getResourceType().toUpperCase() : null, loot);
        if (loot > 0 && b instanceof Storage) {
            String type = ((Storage) b).getResourceType().toUpperCase();
            switch (type) {
                case "WOOD": totalWoodLoot += loot; break;
                case "STONE": totalStoneLoot += loot; break;
                case "FOOD": totalFoodLoot += loot; break;
                case "COIN": totalCoinLoot += loot; break;
            }
            getReplayLog().add(new EventTextLog("Looted " + loot + " " + type));
        }
    }

    private void applyInitialBattleEffects() {
        if (defender.getKingdom().getType() == KingdomType.WINTERFELL) {
            getReplayLog().add(new EventTextLog("Winterfell Bonus: Attacker HP reduced by " + winterfellHealthPercent() + "%"));
            for (SoldierUnit unit : troopsAttacker) if(unit!=null) unit.applyHealthReductionPercentage(winterfellHealthPercent());
        }
        if (defender.getKingdom().getType() == KingdomType.EYRIE) {
            getReplayLog().add(new EventTextLog("Eyrie Bonus: Attacker Power reduced by " + eyrieAttackPercent() + "%"));
            for (SoldierUnit unit : troopsAttacker) if(unit!=null) unit.applyAttackPowerReductionPercentage(eyrieAttackPercent());
        }
    }

    private boolean validateAndUpdateParticipants() {
        if (attacker == null || defender == null || attacker.getGame() == null) return false;
        GameUser freshAttacker = attacker.getGame().getUser(attacker.getId());
        GameUser freshDefender = attacker.getGame().getUser(defender.getId());

        // A player removed from the game meanwhile used to cause a NullPointerException right here.
        if (freshAttacker == null || freshDefender == null) return false;
        if (freshDefender.getKingdom() == null || freshAttacker.getKingdom() == null) return false;
        this.attacker = freshAttacker;
        this.defender = freshDefender;

        this.defenderMap = defender.getKingdom().getUserMap();
        this.defend = defender.getKingdom().getArmyManager().getDefenceManager();
        return true;
    }

    public void markCompleted() {
        this.completed = true;
        if (defender != null) defender.setInFight(false);
    }

    /** Research multiplier of a player's kingdom (1.0 for White Walkers, who have no kingdom). */
    private static double researchOf(GameUser user, com.yourname.got.logic.research.Effect effect) {
        if (user == null || user.getKingdom() == null) return 1.0;
        return com.yourname.got.logic.research.Research.multiplier(user.getKingdom(), effect);
    }

    /** Soldier-level bonus (1.0 at level 1) of this unit's type for this player's kingdom. */
    private static double levelOf(GameUser user, SoldierUnit u) {
        if (user == null || user.getKingdom() == null || u == null) return 1.0;
        return com.yourname.got.logic.model.Army.SoldierLevels.multiplier(user.getKingdom(), u.getType());
    }

    private int calculateRowBasedAttackPower(SoldierUnit[] units) {
        double power = 0;
        int row = 0;
        for (SoldierUnit u : units) {
            if (u != null && u.getCount() > 0) {
                power += u.getTotalAttackPower() * levelOf(attacker, u) * Math.pow(rowEfficiency(), row++);
            }
        }
        return (int) (power * researchOf(attacker, com.yourname.got.logic.research.Effect.ATTACK));
    }

    private int calculateTotalAttackPower(MyLinkedList<SoldierUnit> units) {
        SoldierUnit[] arr = new SoldierUnit[units.size()];
        units.fillArray(arr);
        double power = 0;
        for (SoldierUnit u : arr) {
            if (u != null && u.getCount() > 0) power += u.getTotalAttackPower() * levelOf(defender, u);
        }
        return (int) (power * researchOf(defender, com.yourname.got.logic.research.Effect.ATTACK));
    }

    private int calculateTowerDamage(Position pos) {
        int damage = 0;
        MyLinkedList<DefensiveTower> towers = defend.getTowers();
        if (towers != null) {
            for (DefensiveTower t : towers) {
                if (calculateDistance(t.getPosition(), pos) <= t.getRange()) {
                    damage += t.getAttackPower();
                }
            }
        }
        return (int) (damage * researchOf(defender, com.yourname.got.logic.research.Effect.TOWER));
    }

    private void applyDamageToUnits(SoldierUnit[] units, int damage) {
        if (units == null || damage <= 0) return;
        // "Forge" / "Bulwark": tougher soldiers take less damage (the attackers' own bonus when they are the ones hit).
        double toughness = researchOf(units == troopsAttacker ? attacker : defender, com.yourname.got.logic.research.Effect.HEALTH);
        if (toughness > 1.0 && damage < 9_000_000) damage = (int) Math.ceil(damage / toughness);
        GameUser owner = units == troopsAttacker ? attacker : defender;
        for (SoldierUnit u : units) {
            if (damage <= 0) break;
            if (u != null && u.getCount() > 0) {
                // a higher soldier level means the same blow does less damage to this type
                double lm = levelOf(owner, u);
                int scaled = lm > 1.0 ? (int) Math.ceil(damage / lm) : damage;
                int left = u.getTotalDamage(scaled);
                damage = (lm > 1.0 && left > 0) ? (int) Math.floor(left * lm) : left;
            }
        }
    }

    private void applyDamageToUnits(MyLinkedList<SoldierUnit> units, int damage) {
        if (units == null || damage <= 0) return;
        double toughness = researchOf(defender, com.yourname.got.logic.research.Effect.HEALTH);
        if (toughness > 1.0 && damage < 9_000_000) damage = (int) Math.ceil(damage / toughness);
        Node<SoldierUnit> node = units.getHead();
        while (node != null && damage > 0) {
            SoldierUnit u = node.data;
            Node<SoldierUnit> nextNode = node.next; // Save next ref before potential remove
            if (u != null && u.getCount() > 0) {
                damage = u.getTotalDamage(damage);
                if (u.getCount() == 0) units.remove(u);
            }
            node = nextNode;
        }
    }

    private long getOverallHealth(SoldierUnit[] units) {
        long h = 0;
        if (units != null) for (SoldierUnit u : units) if (u != null) h += u.getTotalHealth();
        return h;
    }

    private long getOverallHealth(MyLinkedList<SoldierUnit> units) {
        // Safe conversion for UI
        SoldierUnit[] arr = new SoldierUnit[units.size()];
        units.fillArray(arr);
        return getOverallHealth(arr);
    }

    private int getOverallSoldierCount(SoldierUnit[] units) {
        int c = 0;
        if (units != null) for (SoldierUnit u : units) if (u != null) c += u.getCount();
        return c;
    }

    private int getOverallSoldierCount(MyLinkedList<SoldierUnit> units) {
        int c = 0;
        Node<SoldierUnit> n = units.getHead();
        while (n != null) {
            if(n.data != null) c += n.data.getCount();
            n = n.next;
        }
        return c;
    }

    private int calculateDistance(Position a, Position b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getY() - b.getY()));
    }

    private SoldierUnit[] getArcherUnits(SoldierUnit[] units) {
        List<SoldierUnit> list = new ArrayList<>();
        for (SoldierUnit u : units) if (u != null && u.getType() == SoldierType.ARCHER) list.add(u);
        return list.toArray(new SoldierUnit[0]);
    }

    private SoldierUnit[] getMeleeUnits(SoldierUnit[] units) {
        List<SoldierUnit> list = new ArrayList<>();
        for (SoldierUnit u : units) if (u != null && u.getType() != SoldierType.ARCHER) list.add(u);
        return list.toArray(new SoldierUnit[0]);
    }

    private TerrainEffect getTerrainEffect(Position position) {
        TerrainType terrainType = defender.getKingdom().getUserMap().mainMap.mainMap[position.getX()][position.getY()].terrainType;
        switch (terrainType) {
            case MOUNTAIN:
                return new TerrainEffect(0.9, 0); // 10% less attack
            case SNOW:
                return new TerrainEffect(0.8, 5); // 20% less attack, 5% hp loss
            default:
                return new TerrainEffect(1.0, 0);
        }
    }

    private void displayLootSummary() {
        GameLog.info("Loot Summary: W:" + totalWoodLoot + " S:" + totalStoneLoot + " F:" + totalFoodLoot + " C:" + totalCoinLoot);
    }

    // Getters
    public GameUser getAttacker() { return attacker; }
    public GameUser getDefender() { return defender; }
    public SoldierUnit[] getAttackerTroops() { return troopsAttacker; }
    public LocalDateTime getStartTime() { return startTime; }
    public SoldierUnit[] getTroopsAttacker() { return troopsAttacker; }
    public int getInitialDuration() { return durationSeconds; }
    public int getElapsedTime() {
        if (startTime == null) return 0;
        return (int) Duration.between(startTime, com.yourname.got.logic.util.GameClock.nowDateTime()).getSeconds();
    }
    public int getRemainingTime() {
        return Math.max(0, durationSeconds - getElapsedTime());
    }

    public int calculateStars() {
        int s = 0;
        if (soldiersDefeated) s++;
        if (complexBreached) s++;
        if (allBuildingsDestroyed) s++;
        return s;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public boolean isCompleted() { return completed; }
}
