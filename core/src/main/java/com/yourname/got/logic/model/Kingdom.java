package com.yourname.got.logic.model;


import com.yourname.got.logic.util.GameLog;
import com.yourname.got.logic.login.GameUser;
import com.yourname.got.logic.enums.*;
import com.yourname.got.logic.model.Army.*;
import com.yourname.got.logic.model.Building.*;
import com.yourname.got.logic.util.MyLinkedList;
import com.yourname.got.logic.util.Node;
import com.yourname.got.logic.model.Building.Camp;


import java.io.Serializable;
import java.time.LocalDateTime;


public class Kingdom implements Serializable {
    private static final long serialVersionUID = 272020211868870129L;

    /** Research tree state (null in games saved before the research tree existed; created on first use). */
    private com.yourname.got.logic.research.ResearchState research;

    /** Walking speed of this kingdom's armies, with the "War Horses" research (1.0 = normal). */
    public Double getMarchSpeed() {
        return getArmyManager().getSoldierSpeed()
            * com.yourname.got.logic.research.Research.multiplier(this, com.yourname.got.logic.research.Effect.MARCH_SPEED);
    }

    public com.yourname.got.logic.research.ResearchState getResearch() {
        if (research == null) research = new com.yourname.got.logic.research.ResearchState();
        return research;
    }
    private KingdomType type;
    private MyLinkedList<Building> buildings;
    private MyLinkedList<Mine> mines;
    private MyLinkedList<Storage> storages;
    private ArmyManager armyManager;
    private MyLinkedList<Mission> activeMissions = new MyLinkedList<>();
    private MyLinkedList<TrainingLogEntry> trainingLogs = new MyLinkedList<>();
    private MyLinkedList<TrainingTask> trainingQueue ;
    private UserSubMap userMap;
    private GameUser owner;
    private int level;
    private LocalDateTime lastSaveTime;
    private WallsOfGate protectiveWall;
    private Position entryPoint;
    private Position portPoint;
    private MyLinkedList<BuildingHistoryEntry> buildingHistory ;
    private Hero hero;
    private int dragonGlass;
    private BattleShip battleShip;
    private int unreadNotifications = 0;
    private transient long lastUpkeepCheckTime = 0;
    // Soldier levels (see SoldierLevels): index 0 = infantry, 1 = archer, 2 = cavalry. Null in old saves = all level 1.
    private int[] soldierLevels;
    private long[] soldierLevelUpEnd;

    private static int levelSlot(com.yourname.got.logic.enums.SoldierType t) {
        return switch (t) { case INFANTRY -> 0; case ARCHER -> 1; case CAVALRY -> 2; default -> -1; };
    }
    public int getSoldierLevel(com.yourname.got.logic.enums.SoldierType t) {
        int i = levelSlot(t);
        return (i < 0 || soldierLevels == null) ? 1 : Math.max(1, soldierLevels[i]);
    }
    public void setSoldierLevel(com.yourname.got.logic.enums.SoldierType t, int level) {
        int i = levelSlot(t);
        if (i < 0) return;
        if (soldierLevels == null) soldierLevels = new int[]{1, 1, 1};
        soldierLevels[i] = level;
    }
    /** Game-clock millis when the running upgrade of this type ends, 0 = none. */
    public long getSoldierLevelUpEnd(com.yourname.got.logic.enums.SoldierType t) {
        int i = levelSlot(t);
        return (i < 0 || soldierLevelUpEnd == null) ? 0L : soldierLevelUpEnd[i];
    }
    public void setSoldierLevelUpEnd(com.yourname.got.logic.enums.SoldierType t, long end) {
        int i = levelSlot(t);
        if (i < 0) return;
        if (soldierLevelUpEnd == null) soldierLevelUpEnd = new long[3];
        soldierLevelUpEnd[i] = end;
    }


    public Kingdom(KingdomType type,Map mainMap, int startX, int startY, int width, int height,int x,int y,int xP,int yP) {
        this.type = type;
        entryPoint=new Position(x, y);
        portPoint = new Position(xP,yP);
        userMap=new UserSubMap(mainMap,startX,startY,width,height,entryPoint);
        if (type==KingdomType.IRON_ISLANDS) {
            this.battleShip = new BattleShip();
        } else {
            this.battleShip = null;
        }
        this.level = 1;
        this.lastSaveTime = LocalDateTime.now();
        this.buildings = new MyLinkedList<>();
        this.mines = new MyLinkedList<>();
        this.storages = new MyLinkedList<>();
        this.armyManager = new ArmyManager();
        this.trainingLogs = new MyLinkedList<>();
        this.trainingQueue = new MyLinkedList<>();
        this.buildingHistory = new MyLinkedList<>();

        Castle castle = new Castle(this);
        castle.markAsBuilt();
        userMap.addBuildingInMap(castle,6,6);
        getBuildings().add(castle);

        if (type==KingdomType.DRAGONSTONE){
            this.addDragonGlass(100);
            var hero = this.getHero();
            if (hero != null && !hero.isUnlocked()) {
                hero.unlock();
                GameLog.info("🦸‍♂️ Hero " + hero.getName() + " has been unlocked!");
            }
        }

        buildPerimeterWalls(mainMap,startX,startY);
        if (type == KingdomType.IRON_ISLANDS) {
            for (int dx = -1; dx <= 13; dx++) {
                for (int dy = -1; dy <= 13; dy++) {
                    boolean isOutsidePerimeter = (dx == -1 || dx == 13 || dy == -1 || dy == 13);

                    if (isOutsidePerimeter) {
                        int globalX = startX + dx;
                        int globalY = startY + dy;

                        if (globalX < 0 || globalY < 0 || globalX >= mainMap.getMap().length || globalY >= mainMap.getMap()[0].length)
                            continue;

                        Tile tile = mainMap.getMap()[globalX][globalY];
                        tile.setTerrainType(TerrainType.SEA);
                        tile.setObjectOnTile(new ObjectOnTile("Sea"));
                        tile.setEmpty(false);
                    }
                }
            }
            setPort(mainMap, x, y);
            setPort(mainMap, xP, yP);
        } else {
            setPort(mainMap, xP, yP);
            setGate(mainMap,x,y);
        }
    }

    public ArmyManager getArmyManager() {
        return armyManager;
    }
    public MyLinkedList<TrainingLogEntry> getTrainingLogs() {
        return trainingLogs;
    }
    public MyLinkedList<TrainingTask> getTrainingQueue() {
        if (trainingQueue == null) this.trainingQueue = new MyLinkedList<>();
        return trainingQueue;
    }

    public Castle getCastle() {
        for (Building b : buildings) {
            if (b instanceof Castle castle) {
                return castle;
            }
        }
        return null;
    }
    private void buildPerimeterWalls(Map mainMap, int startX, int startY) {
        for (int dx = 0; dx < 13; dx++) {
            for (int dy = 0; dy < 13; dy++) {
                if (dx == 0 || dy == 0 || dx == 12 || dy == 12) { // فقط مرزها
                    int globalX = startX + dx;
                    int globalY = startY + dy;

                    // جلوگیری از جایگزینی Gate و Port
                    if ((globalX == entryPoint.getX() && globalY == entryPoint.getY()) ||
                        (globalX == portPoint.getX() && globalY == portPoint.getY())) {
                        continue; // از این مختصات عبور کن
                    }
                    WallsOfGate wall = new WallsOfGate(this);
                    Tile tile = mainMap.getMap()[globalX][globalY];
                    tile.setObjectOnTile(new ObjectOnTile("WallsOfGate"));
                    tile.setEmpty(false);
                    tile.getObjectOnTile().setBuilding(wall);
                    armyManager.getDefenceManager().DefenseComplex.setWall(wall);
/// //////////////////////////////
                    this.buildings.add(wall); // <<<<<<< این خط را اضافه کنید

                }
            }
        }
    }

    private void setGate(Map mainMap,int x,int y){
        Tile tile = mainMap.getMap()[x][y];
        tile.setObjectOnTile(new ObjectOnTile("Gate"));
        tile.setEmpty(false);
        Gate gate=new Gate(this);
        tile.getObjectOnTile().setBuilding(gate);
        armyManager.getDefenceManager().DefenseComplex.setGate(gate);
        this.buildings.add(gate);


    }
    private void setPort(Map mainMap,int x,int y){
        Tile tile = mainMap.getMap()[x][y];
        tile.setObjectOnTile(new ObjectOnTile("Port"));
        tile.setEmpty(false);
        Port port=new Port(this,true);
        tile.getObjectOnTile().setBuilding(port);
        armyManager.getDefenceManager().DefenseComplex.setPort(port);
        this.buildings.add(port);
        port.status=Status.stable;

    }
    public BattleShip getBattleShip() {
        return this.battleShip;
    }

    public void setRentedBattleShip(BattleShip ship) {
        this.battleShip = ship;
    }

    public void removeRentedShip() {
        if (this.battleShip != null && this.battleShip.isRented) {
            this.battleShip = null;
        }
    }

    public void printMap() {
        GameLog.info("=== Kingdom: " + type + " ===");
        for (Building b : buildings) {
            GameLog.info(b);
        }
    }

    public void addMine(Mine mine) {
        this.mines.add(mine);
    }

    public void addStorage(Storage storage) {
        this.storages.add(storage);
    }

    public KingdomType getType() {
        return this.type;
    }

    public MyLinkedList<Building> getBuildings() {
        return this.buildings;
    }

    public MyLinkedList<Mine> getMines() {
        return this.mines;
    }

    public MyLinkedList<Storage> getStorages() {
        return this.storages;
    }

    public GameUser getOwner() {
        return owner;
    }

    public int getLevel() {
        return level;
    }

    public LocalDateTime getLastSaveTime() {
        return lastSaveTime;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public void setOwner(GameUser owner) {
        this.owner = owner;
    }

    public void setLastSaveTime(LocalDateTime time) {
        this.lastSaveTime = time;
    }

    public Position getEntryPoint() {
        return entryPoint;
    }
    public Position getPortPoint() {
        return portPoint;
    }

    public UserSubMap getUserMap() {
        return userMap;
    }

    public void showAllResources() {
        GameLog.info("📦 Your Current Resources:");

        String[] types = {"WOOD", "STONE", "FOOD" ,  "COIN"};

        for (String type : types) {
            int amount = 0;
            int capacity = 0;

            Node<Storage> node = storages.getHead();
            while (node != null) {
                Storage s = node.data;
                if (s.getResourceType().equals(type)) {
                    amount += s.getQuantity();
                    capacity += s.getMaxCapacity();
                }
                node = node.next;
            }

            GameLog.info("- " + type + ": " + amount + " / " + capacity);
        }
        GameLog.info("- DRAGONGLASS: " + dragonGlass);
    }

    public void  addResource(ResourceType resourceType, int  totalGoldReward) {

    }

    public int countBuildingOfType(String buildingName) {
        int count = 0;
        for (Building b : this.getBuildings()) {
            if (b.getName().equalsIgnoreCase(buildingName)) {
                if (b.isActiveBuilding() || b.isFreezeBuilding()) {
                    count++;
                }
            }
        }
        return count;
    }

    public int countMinesOfType(String type) {
        int count = 0;
        for (Mine mine : mines) {
            if ((mine.isActiveBuilding()||mine.isFreezeBuilding()) && mine.getResourceType().equalsIgnoreCase(type)) {
                count++;
            }
        }
        return count;
    }

    public boolean spendResources(String type, int amount) {
        Node<Storage> node = storages.getHead();

        if (getTotalResources(type) < amount) {
            GameLog.info("⛔ Not enough " + type + "!");
            return false;
        }

        while (amount > 0 && node != null) {
            Storage s = node.data;
            if (s.getResourceType().equalsIgnoreCase(type)) {
                int canUse = Math.min(amount, s.getQuantity());
                s.useResource(canUse);
                amount -= canUse;
            }
            node = node.next;
        }

        return true;
    }
    public boolean addResources(String type, int amount) {
        Node<Storage> node = storages.getHead();
        while (amount > 0 && node != null) {
            Storage s = node.data;
            if (s.getResourceType().equalsIgnoreCase(type)) {
                int add=s.addResource(amount);
                amount -= add;
            }
            node = node.next;
        }

        return true;
    }

public int getTotalSoldierCapacity() {
    // Only camps that are really built (and not destroyed) provide room.
    // Camps that are still under construction must not count (they used to).
    int totalCapacity = 0;
    if (this.buildings == null) {
        return 0;
    }
    for (Building b : this.buildings) {
        if (b instanceof Camp camp && camp.isBuilt() && !camp.isDestroyed()) {
            totalCapacity += camp.getMaxCapacity();
        }
    }
    return totalCapacity;
}

    /**
     * Soldiers that are currently away from home on one of this kingdom's own
     * (not yet finished) attack missions. They still occupy camp space.
     */
    public int getDeployedSoldierCount() {
        if (owner == null || owner.getGame() == null) return 0;
        MyLinkedList<Mission> missions = owner.getGame().getMissions();
        if (missions == null) return 0;
        int total = 0;
        for (Mission m : missions) {
            if (m == null || m.isCompleted() || m.getAttacker() == null) continue;
            if (m.getAttacker().getId() != owner.getId()) continue;
            SoldierUnit[] troops = m.getAttackerTroops();
            if (troops == null) continue;
            for (SoldierUnit u : troops) {
                if (u != null) total += u.getCount();
            }
        }
        return total;
    }

    /** Mercenary quarters outside the walls: this many hired soldiers per Castle level. */
    public static final int MERCENARY_SLOTS_PER_CASTLE_LEVEL = 20;

    /**
     * Soldiers hired on the market do not sleep in the camps; they are quartered outside the walls under the
     * banner of the Castle. Their room grows with the Castle level, so buying a big package can never block
     * the training of the lord's own levy any more (it used to fill the camps and every queued soldier was lost).
     */
    public int getMercenaryCapacity() {
        Castle c = getCastle();
        if (c == null || c.isDestroyed()) return 0;
        return c.getLevel() * com.yourname.got.logic.Balance.BalanceConfig.integer(
            "mercenary.slots.per.castle.level", MERCENARY_SLOTS_PER_CASTLE_LEVEL, 0, 1000);
    }

    /** Hired soldiers: at home + away on missions. */
    public int getMercenaryCount() {
        int n = (armyManager != null) ? armyManager.countMercenariesAtHome() : 0;
        if (owner != null && owner.getGame() != null && owner.getGame().getMissions() != null) {
            for (Mission m : owner.getGame().getMissions()) {
                if (m == null || m.isCompleted() || m.getAttacker() == null || m.getAttacker().getId() != owner.getId()) continue;
                SoldierUnit[] troops = m.getAttackerTroops();
                if (troops == null) continue;
                for (SoldierUnit u : troops) {
                    if (u == null || u.getSoldiers() == null) continue;
                    for (Soldier s : u.getSoldiers()) if (s != null && s.isMercenary()) n++;
                }
            }
        }
        return n;
    }

    public int getFreeMercenarySlots() {
        return Math.max(0, getMercenaryCapacity() - getMercenaryCount());
    }

    /** Soldiers that live in the camps (trained by the lord): owned minus hired. */
    public int getTrainedSoldierCount() {
        return Math.max(0, getOwnedSoldierCount() - getMercenaryCount());
    }

    /** Every soldier this kingdom owns: at home + away on missions. */
    public int getOwnedSoldierCount() {
        int atHome = (armyManager != null) ? armyManager.getTotalSoldier() : 0;
        return atHome + getDeployedSoldierCount();
    }

    /** Free camp slots, NOT counting soldiers still waiting in the training queue. */
    public int getFreeSoldierSlots() {
        return Math.max(0, getTotalSoldierCapacity() - getTrainedSoldierCount()); // camps house only the trained levy
    }

    /** Free camp slots after reserving one slot for every soldier already queued for training. */
    public int getFreeTrainingSlots() {
        int queued = (trainingQueue != null) ? trainingQueue.getSize() : 0;
        return Math.max(0, getFreeSoldierSlots() - queued);
    }

    public void detuctResources(int wood, int stone, int coin , int food) {
        spendResources("Wood", wood);
        spendResources("Stone", stone);
        spendResources("Coin", coin);
        spendResources("Food", food);
    }

    public boolean canAffordResources(int wood, int stone, int coin , int food) {
        return getTotalResources("Wood") >= wood && getTotalResources("Stone") >= stone && getTotalResources("COIN") >= coin && getTotalResources("Food") >= food;
    }

    public int getTotalResources(String type) {
        int totalAvailable = 0;
        for (Storage s : storages) {
            if (s.getResourceType().equalsIgnoreCase(type)) {
                totalAvailable += s.getQuantity();
            }
        }
        return totalAvailable;
    }
    public int getTotalCapacity(String type) {
        int totalCapacity = 0;
        for (Storage s : storages) {
            if (s.getResourceType().equalsIgnoreCase(type)) {
                totalCapacity += s.getMaxCapacity();
            }
        }
        return totalCapacity;
    }
    public Barrack getFirstAvailableBarrack() {
        for (Building b : this.buildings) {
            if (b instanceof Barrack && b.isBuilt()) {
                return (Barrack) b;
            }
        }
        return null;
    }

    public int getTotalFreeCampCapacity() {
        return getFreeSoldierSlots();
    }

    public int countBuildingsOfType(String buildingType) {
        if (this.buildings == null || buildingType == null || buildingType.isEmpty()) {
            return 0;
        }

        int count = 0;
        String typeToCompare = buildingType.replace(" ", "");

        for (Building b : this.buildings) {
            if (b != null && b.getClass().getSimpleName().equalsIgnoreCase(typeToCompare)) {
                count++;
            }
        }
        return count;
    }

    public int countStoragesOfType(String type) {
        int count = 0;
        for (Storage storage : storages) {
            if ((storage.isActiveBuilding() || storage.isFreezeBuilding()) && storage.getResourceType().equalsIgnoreCase(type)) {
                count++;
            }
        }
        return count;
    }

    public void showBuildingStatuses(int gameSpeed) {
        GameLog.info("📋 Building Status Overview: \n");

        System.out.printf("%-15s %-10s %-10s %-12s %-10s %-20s %-20s %-20s\n",
            "🏛️ نام ساختمان", "Level", "X", "Y", "وضعیت", "سلامت", "⏳ ساخت/ارتقاء", "🛠️ تعمیر");

        GameLog.info("=".repeat(125));

        for (Building b : buildings) {
            GameLog.info(b.getStatusReport(gameSpeed , this.getUserMap()));
        }
    }


    public void addHistory(String action, Building building) {
        if (buildingHistory == null)
            buildingHistory = new MyLinkedList<>();
        BuildingHistoryEntry entry = new BuildingHistoryEntry(action, building.getName(),userMap.globalToLocal(building.getPosition()).getX()+1, userMap.globalToLocal(building.getPosition()).getY()+1);
        buildingHistory.add(entry);
    }

    public void addHistory(String action, DefenseComplex complex) {
        if (buildingHistory == null)
            buildingHistory = new MyLinkedList<>();

        BuildingHistoryEntry entry = new BuildingHistoryEntry(
            action,
            "Defense complex",
            complex.getGate() != null ? userMap.globalToLocal(complex.getGate().getPosition()).getX()+1 : -1,
            complex.getGate() != null ? userMap.globalToLocal(complex.getGate().getPosition()).getY()+1 : -1
        );
        buildingHistory.add(entry);
    }

    public Boolean hasPort() {
        Node<Building> current = buildings.getHead();
        while (current != null) {
            if (current.data instanceof Port) {
                return current.data.getStatus() == Status.stable;

            }
            current = current.next;
        }
        return false;
    }

    public void showBuildingHistory() {
        GameLog.info("\n📜 تاریخچه ساخت‌وساز:");
        if (buildingHistory == null || buildingHistory.isEmpty()) {
            GameLog.info("هیچ فعالیتی ثبت نشده است.");
            return;
        }
        for (BuildingHistoryEntry entry : buildingHistory) {
            GameLog.info(entry.getFormattedEntry());
        }
    }

    public Port getPort() {
        if (this.buildings == null) {
            return null;
        }
        for (Building b : this.buildings) {
            if (b instanceof Port) {
                return (Port) b;
            }
        }
        return null;
    }

    public void showTrainingLogs() {
        GameLog.info("\n📜 Training Log:");
        if (trainingLogs.isEmpty()) {
            GameLog.info("No training has been completed yet.");
            return;
        }

        for (TrainingLogEntry log : trainingLogs) {
            GameLog.info(log);
        }
    }
    public Boolean hasCrowTower(){
        Node<Building> current=buildings.getHead();
        while (current!=null){
            if(current.data.getName().equals("Crow Tower")){
                if(current.data.status== Status.stable)
                    return true;
                return false;
            }
            current=current.next;
        }
        return false;
    }
    public Boolean hasTransport(){
        Node<Building> current=buildings.getHead();
        while (current!=null){
            if(current.data.getName().equals("Transport")){
                if(current.data.status== Status.stable)
                    return true;
                return false;
            }
            current=current.next;

        }
        return false;
    }

    public boolean hasSpy() {
        for (SoldierUnit unit : armyManager.getDefenceManager().getDefenders()) {
            if (unit.getType() == SoldierType.SPY && unit.getCount() > 0) {
                return true;
            }
        }

        // Dragonstone cannot train spies (no barracks) and spies are not sold on the market:
        // its dragons act as the spy.
        if (this.getType()==KingdomType.DRAGONSTONE && getHero()!=null
                && getHero().isUnlocked() && !getHero().isDead()) {
            return true;
        }

        for (TrainingTask task : trainingQueue) {
            if (task.getType() == SoldierType.SPY) {
                return true;
            }
        }

        return false;
    }
    public SoldierUnit getSpy(){
        for (SoldierUnit unit : armyManager.getDefenceManager().getDefenders()) {
            Node<Soldier> current=unit.getSoldiers().getHead();
            if (unit.getType() == SoldierType.SPY && unit.getCount() > 0) {
                return unit;
            }
        }
        return null;
    }



    public Hero getHero() {
        if (hero == null) {
            hero = HeroFactory.createHeroFor(this.type);
        }
        return hero;
    }

    public void addDragonGlass(int amount) {
        dragonGlass += amount;
    }


    public void equipSoldiersWithDragonGlass(int amount) {
        int equipped = 0;
        for (SoldierUnit unit : armyManager.getDefenceManager().getDefenders()) {
            Node<Soldier> current = unit.getSoldiers().getHead();
            while (current != null && equipped < amount) {
                Soldier s = current.data;
                if (!s.isEquippedWithDragonGlass()) {
                    s.equipDragonGlass();
                    equipped++;
                }
                current = current.next;
            }
        }
        dragonGlass -= equipped;
        GameLog.info("🧪 " + equipped + " سرباز با شیشه اژدها تجهیز شدند.");
    }

    public int processBuildingDestruction(Building destroyedBuilding, Kingdom attackerKingdom) {
        // The guard used to test the status, but the destroyed flag was never set by combat damage, so a
        // building could be hit down to 0 strength and still count as "not destroyed" (endless attack loop).
        if (destroyedBuilding == null || destroyedBuilding.isDestroyed()) {
            return 0;
        }

        int lootAmount = 0;
        if (destroyedBuilding instanceof Storage) {
            Storage storage = (Storage) destroyedBuilding;
            int lootPercent = com.yourname.got.logic.Balance.BalanceConfig.integer("loot.percent", 50, 0, 100);
            int taken = (int) ((long) storage.getQuantity() * lootPercent / 100);
            if (attackerKingdom != null) { // "Spoils of War"
                taken = (int) Math.min((long) storage.getQuantity(), Math.round(taken
                    * com.yourname.got.logic.research.Research.multiplier(attackerKingdom, com.yourname.got.logic.research.Effect.LOOT)));
            }
            if (taken > 0) {
                storage.useResource(taken);
                if (attackerKingdom != null) { // White Walkers (no attacker kingdom) just destroy the stock
                    attackerKingdom.addResources(storage.getResourceType(), taken);
                    lootAmount = taken;
                }
            }
        }

        destroyedBuilding.setStrength(0);
        destroyedBuilding.destroy(); // isDestroyed = true, status = destroyed: the owner can now repair it

        // The ruin STAYS on its tile (it used to be replaced by an anonymous "Rubble" object that could be
        // neither repaired nor built over, so a raided kingdom could never rebuild).
        if (userMap != null && userMap.arrangement != null) {
            userMap.arrangement.delete(destroyedBuilding);
        }

        addHistory("Destroyed", destroyedBuilding);
        return lootAmount;
    }

    public int getEquippedSoldierCount() {
        int count = 0;
        for (SoldierUnit unit : armyManager.getDefenceManager().getDefenders()) {
            Node<Soldier> current = unit.getSoldiers().getHead();
            while (current != null) {
                if (current.data.isEquippedWithDragonGlass()) {
                    count++;
                }
                current = current.next;
            }
        }
        return count;
    }

    public void unequipAllDragonGlass() {
        for (SoldierUnit unit : armyManager.getDefenceManager().getDefenders()) {
            Node<Soldier> current = unit.getSoldiers().getHead();
            while (current != null) {
                current.data.setEquippedWithDragonGlass(false);
                current = current.next;
            }
        }
    }

    public int getUnreadNotifications() {
        return unreadNotifications;
    }

    public void incrementUnreadNotifications() {
        this.unreadNotifications++;
    }

    public void resetUnreadNotifications() {
        this.unreadNotifications = 0;
    }

    public CrowTower getCrowTower() {
        Node<Building> current = buildings.getHead();
        while (current != null) {
            if (current.data instanceof CrowTower) {
                if (current.data.getStatus() == Status.stable) {
                    return (CrowTower) current.data;
                }
            }
            current = current.next;
        }
        return null;
    }


    public void registerNewBuilding(Building newBuilding) {
        if (this.buildings == null) {
            this.buildings = new MyLinkedList<>();
        }
        this.buildings.add(newBuilding);

        if (newBuilding instanceof Mine) {
            if (this.mines == null) {
                this.mines = new MyLinkedList<>();
            }
            this.mines.add((Mine) newBuilding);
        }

        if (newBuilding instanceof Storage) {
            if (this.storages == null) {
                this.storages = new MyLinkedList<>();
            }
            this.storages.add((Storage) newBuilding);
        }

    }

    public boolean hasDragonGlass() {
        return dragonGlass > 0;
    }

    public int getDragonGlass() {
        return dragonGlass;
    }

    public long getLastUpkeepCheckTime() {
        if (this.lastUpkeepCheckTime == 0) {
            this.lastUpkeepCheckTime = com.yourname.got.logic.util.GameClock.now();
        }
        return lastUpkeepCheckTime;
    }

    public void setLastUpkeepCheckTime(long time) {
        this.lastUpkeepCheckTime = time;
    }
}
