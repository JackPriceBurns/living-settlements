package livingsettlements.relationship;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;
import necesse.engine.registries.BuffRegistry;
import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;
import necesse.engine.util.GameRandom;
import necesse.engine.world.worldData.SettlementsWorldData;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.friendly.human.ElderHumanMob;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.entity.mobs.ObjectUserActive;
import necesse.entity.objectEntity.BenchObjectEntity;
import necesse.entity.objectEntity.ChairObjectEntity;
import necesse.entity.objectEntity.ObjectEntity;
import necesse.level.maps.levelData.settlementData.LevelSettler;
import necesse.level.maps.levelData.settlementData.ServerSettlementData;
import necesse.level.maps.levelData.settlementData.SettlementBed;
import necesse.level.maps.levelData.settlementData.settler.SettlerMob;

public class RelationshipManager {

    private static final ConcurrentHashMap<Integer, RelationshipManager> instances = new ConcurrentHashMap<Integer, RelationshipManager>();
    private static final ConcurrentHashMap<Integer, Integer> mobToSettlement = new ConcurrentHashMap<Integer, Integer>();
    private static final ConcurrentHashMap<Integer, String> mobNames = new ConcurrentHashMap<Integer, String>();
    private static final ConcurrentHashMap<Integer, Integer> mobSeeds = new ConcurrentHashMap<Integer, Integer>();

    private static final int TICK_INTERVAL = 10;
    private static final float PROXIMITY_RANGE = 320.0f;
    private static final float SITTING_RANGE = 160.0f; // ~5 tiles
    private static final float THOUGHT_BUBBLE_CHANCE = 0.10f;
    private static final float HAPPINESS_SCALE = 0.3f;
    private static final float HAPPINESS_CAP = 20.0f;
    private static final float DECAY_PER_TICK = 0.08f;
    private static final int SAVE_VERSION = 4;
    private static final int NEIGHBOR_CHECK_RANGE = 15; // tiles, matches NeighborHappinessHelper

    private final Map<Long, RelationshipData> relationships;
    private final CourtshipManager courtshipManager;
    private final TimedMoodManager timedMoodManager;
    private final Map<Integer, Long> missesPartnerSince;
    private final Map<Integer, Long> badNeighborSince;
    private long internalTick;

    public RelationshipManager() {
        this.relationships = new HashMap<Long, RelationshipData>();
        this.courtshipManager = new CourtshipManager();
        this.timedMoodManager = new TimedMoodManager();
        this.missesPartnerSince = new HashMap<Integer, Long>();
        this.badNeighborSince = new HashMap<Integer, Long>();
        this.internalTick = 0;
    }

    public static RelationshipManager getOrCreate(int settlementUniqueID) {
        RelationshipManager mgr = instances.get(settlementUniqueID);
        if (mgr == null) {
            mgr = new RelationshipManager();
            instances.put(settlementUniqueID, mgr);
        }
        return mgr;
    }

    public static RelationshipManager get(int settlementUniqueID) {
        return instances.get(settlementUniqueID);
    }

    public static RelationshipManager getByMobID(int mobUniqueID) {
        Integer settlementID = mobToSettlement.get(mobUniqueID);
        if (settlementID == null) return null;
        return instances.get(settlementID);
    }

    public static String getMobName(int mobUniqueID) {
        return mobNames.get(mobUniqueID);
    }

    public static void remove(int settlementUniqueID) {
        instances.remove(settlementUniqueID);
    }

    /**
     * Resets relationship data for a single settlement.
     * Returns a summary string of what was cleared.
     */
    public static String resetSettlement(int settlementID) {
        RelationshipManager mgr = instances.get(settlementID);
        if (mgr == null) {
            return "No relationship data found for this settlement.";
        }

        int totalRelationships = mgr.relationships.size();
        int totalPartnerships = mgr.courtshipManager.getPartnerships().size();
        int totalMoods = mgr.timedMoodManager.totalModifierCount();

        mgr.relationships.clear();
        mgr.courtshipManager.getPartnerships().clear();
        mgr.timedMoodManager.clearAll();
        mgr.missesPartnerSince.clear();
        mgr.badNeighborSince.clear();
        mgr.internalTick = 0;

        // Clean up mob lookups for this settlement
        Iterator<Map.Entry<Integer, Integer>> it = mobToSettlement.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> entry = it.next();
            if (entry.getValue() == settlementID) {
                mobNames.remove(entry.getKey());
                mobSeeds.remove(entry.getKey());
                it.remove();
            }
        }

        return "Reset settlement " + settlementID + ": cleared "
                + totalRelationships + " relationships, "
                + totalPartnerships + " partnerships, "
                + totalMoods + " timed moods";
    }

    /**
     * Dumps all mod data as a JSON string for debugging.
     */
    public static String dumpAllDataJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");

        // --- Settlers ---
        sb.append("  \"settlers\": {\n");
        boolean firstSettler = true;
        for (Map.Entry<Integer, String> entry : mobNames.entrySet()) {
            int mobID = entry.getKey();
            String name = entry.getValue();
            Integer seed = mobSeeds.get(mobID);
            Integer settlementID = mobToSettlement.get(mobID);

            if (!firstSettler) sb.append(",\n");
            firstSettler = false;

            sb.append("    \"").append(mobID).append("\": {\n");
            sb.append("      \"name\": \"").append(escapeJson(name)).append("\",\n");
            sb.append("      \"settlementID\": ").append(settlementID != null ? settlementID : "null").append(",\n");

            if (seed != null) {
                // Personality
                List<TraitInstance> traits = PersonalityUtil.getTraits(seed);
                sb.append("      \"personality\": [");
                for (int i = 0; i < traits.size(); i++) {
                    TraitInstance ti = traits.get(i);
                    if (i > 0) sb.append(", ");
                    sb.append("{\"trait\": \"").append(ti.trait.name())
                      .append("\", \"intensity\": ").append(String.format("%.2f", ti.intensity)).append("}");
                }
                sb.append("],\n");

                // Sexual preference
                sb.append("      \"sexualPreference\": \"").append(AttractionUtil.getPreference(seed).name()).append("\",\n");
                sb.append("      \"gender\": \"").append(AttractionUtil.getGender(seed).name()).append("\"\n");
            } else {
                sb.append("      \"personality\": [],\n");
                sb.append("      \"sexualPreference\": \"UNKNOWN\",\n");
                sb.append("      \"gender\": \"UNKNOWN\"\n");
            }

            sb.append("    }");
        }
        sb.append("\n  },\n");

        // --- Per-settlement data ---
        sb.append("  \"settlements\": {\n");
        boolean firstSettlement = true;
        for (Map.Entry<Integer, RelationshipManager> instEntry : instances.entrySet()) {
            int settlementID = instEntry.getKey();
            RelationshipManager mgr = instEntry.getValue();

            if (!firstSettlement) sb.append(",\n");
            firstSettlement = false;

            sb.append("    \"").append(settlementID).append("\": {\n");

            // Relationships
            sb.append("      \"relationships\": [\n");
            boolean firstRel = true;
            for (Map.Entry<Long, RelationshipData> relEntry : mgr.relationships.entrySet()) {
                long key = relEntry.getKey();
                int from = RelationshipPair.unpackFrom(key);
                int to = RelationshipPair.unpackTo(key);
                float score = relEntry.getValue().getFriendshipScore();

                if (!firstRel) sb.append(",\n");
                firstRel = false;

                String fromName = mobNames.containsKey(from) ? mobNames.get(from) : "?";
                String toName = mobNames.containsKey(to) ? mobNames.get(to) : "?";

                sb.append("        {\"from\": ").append(from)
                  .append(", \"fromName\": \"").append(escapeJson(fromName))
                  .append("\", \"to\": ").append(to)
                  .append(", \"toName\": \"").append(escapeJson(toName))
                  .append("\", \"score\": ").append(String.format("%.1f", score)).append("}");
            }
            sb.append("\n      ],\n");

            // Partnerships
            sb.append("      \"partnerships\": [\n");
            boolean firstPart = true;
            for (Partnership p : mgr.courtshipManager.getPartnerships()) {
                if (!firstPart) sb.append(",\n");
                firstPart = false;

                String nameA = mobNames.containsKey(p.getPartnerA()) ? mobNames.get(p.getPartnerA()) : "?";
                String nameB = mobNames.containsKey(p.getPartnerB()) ? mobNames.get(p.getPartnerB()) : "?";

                sb.append("        {\"partnerA\": ").append(p.getPartnerA())
                  .append(", \"nameA\": \"").append(escapeJson(nameA))
                  .append("\", \"partnerB\": ").append(p.getPartnerB())
                  .append(", \"nameB\": \"").append(escapeJson(nameB))
                  .append("\", \"formationTick\": ").append(p.getFormationTick()).append("}");
            }
            sb.append("\n      ],\n");

            // Timed moods
            sb.append("      \"timedMoods\": {\n");
            boolean firstMobMood = true;
            for (Map.Entry<Integer, List<TimedMoodModifier>> moodEntry : mgr.timedMoodManager.getAllEntries().entrySet()) {
                int mobID = moodEntry.getKey();
                List<TimedMoodModifier> moods = moodEntry.getValue();
                if (moods.isEmpty()) continue;

                if (!firstMobMood) sb.append(",\n");
                firstMobMood = false;

                String mName = mobNames.containsKey(mobID) ? mobNames.get(mobID) : "?";
                sb.append("        \"").append(mobID).append(" (").append(escapeJson(mName)).append(")\": [");
                for (int i = 0; i < moods.size(); i++) {
                    TimedMoodModifier mod = moods.get(i);
                    if (i > 0) sb.append(", ");
                    sb.append("{\"type\": \"").append(escapeJson(mod.getLocaleKey()))
                      .append("\", \"happiness\": ").append(mod.getHappiness())
                      .append(", \"remaining\": ").append(mod.getRemainingTicks());
                    if (mod.getNameParam() != null) {
                        sb.append(", \"name\": \"").append(escapeJson(mod.getNameParam())).append("\"");
                    }
                    sb.append("}");
                }
                sb.append("]");
            }
            sb.append("\n      },\n");

            // Active courtship
            PendingCourtship ac = mgr.courtshipManager.getActiveCourtship();
            if (ac != null) {
                String askerName = mobNames.containsKey(ac.askerID) ? mobNames.get(ac.askerID) : "?";
                String targetName = mobNames.containsKey(ac.targetID) ? mobNames.get(ac.targetID) : "?";
                sb.append("      \"activeCourtship\": {\"asker\": \"").append(escapeJson(askerName))
                  .append("\", \"target\": \"").append(escapeJson(targetName))
                  .append("\", \"phase\": \"").append(ac.getPhase().name())
                  .append("\", \"phaseTick\": ").append(ac.getPhaseTick()).append("}\n");
            } else {
                sb.append("      \"activeCourtship\": null\n");
            }

            sb.append("    }");
        }
        sb.append("\n  }\n");

        sb.append("}");
        return sb.toString();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public void tickRelationships(ServerSettlementData settlement) {
        internalTick++;

        // Timed mood decay runs every tick (every second) for accurate decay
        timedMoodManager.tick();

        // Build active settler list (needed for courtship ticking too)
        ArrayList<LevelSettler> settlers = settlement.settlers;
        List<ActiveSettler> active = new ArrayList<ActiveSettler>();
        if (settlers.size() >= 2) {
            for (int i = 0; i < settlers.size(); i++) {
                LevelSettler ls = settlers.get(i);
                SettlerMob sm = ls.getMob();
                if (sm == null) continue;
                Mob mob = sm.getMob();
                if (mob == null || mob.removed()) continue;
                if (mob instanceof ElderHumanMob) continue;
                if (mob.buffManager.hasBuff(BuffRegistry.SLEEPING)) continue;
                active.add(new ActiveSettler(ls, mob));
                mobToSettlement.put(mob.getUniqueID(), settlement.uniqueID);
                mobNames.put(mob.getUniqueID(), mob.getDisplayName());
                mobSeeds.put(mob.getUniqueID(), ls.settlerSeed);
            }
        }

        // Active courtship ticks every second (needs per-second resolution for approach/conversation)
        if (active.size() >= 2) {
            courtshipManager.tickActiveCourtship(internalTick, active, relationships, timedMoodManager);
        }

        // Drain courtship notifications (accept/reject happen during tickActiveCourtship)
        drainCourtshipNotifications(settlement);

        // The rest runs on TICK_INTERVAL
        if (internalTick % TICK_INTERVAL != 0) {
            return;
        }

        if (active.size() < 2) {
            return;
        }

        // Passive decay
        for (RelationshipData data : relationships.values()) {
            float score = data.getFriendshipScore();
            if (score > 0) {
                data.adjustFriendshipScore(-DECAY_PER_TICK);
            } else if (score < 0) {
                data.adjustFriendshipScore(DECAY_PER_TICK);
            }
        }

        // Pairwise proximity check — each pair generates TWO directional updates
        for (int i = 0; i < active.size(); i++) {
            for (int j = i + 1; j < active.size(); j++) {
                ActiveSettler a = active.get(i);
                ActiveSettler b = active.get(j);

                float dx = a.mob.x - b.mob.x;
                float dy = a.mob.y - b.mob.y;
                float distSq = dx * dx + dy * dy;

                if (distSq <= PROXIMITY_RANGE * PROXIMITY_RANGE) {
                    processDirectionalInteraction(a, b, InteractionType.PROXIMITY);
                    processDirectionalInteraction(b, a, InteractionType.PROXIMITY);

                    // Activity-based interactions (stack on top of proximity)
                    if (a.mob instanceof HumanMob && b.mob instanceof HumanMob) {
                        HumanMob humanA = (HumanMob) a.mob;
                        HumanMob humanB = (HumanMob) b.mob;

                        if (humanA.hasActiveJob() && humanB.hasActiveJob()) {
                            processDirectionalInteraction(a, b, InteractionType.WORK_TOGETHER);
                            processDirectionalInteraction(b, a, InteractionType.WORK_TOGETHER);
                        }

                        if (distSq <= SITTING_RANGE * SITTING_RANGE
                                && isSitting(humanA) && isSitting(humanB)) {
                            processDirectionalInteraction(a, b, InteractionType.SITTING_TOGETHER);
                            processDirectionalInteraction(b, a, InteractionType.SITTING_TOGETHER);
                        }
                    }

                    // Thought bubbles based on observer A's score toward B
                    long keyAB = RelationshipPair.pack(a.mob.getUniqueID(), b.mob.getUniqueID());
                    RelationshipData dataAB = relationships.get(keyAB);
                    if (dataAB != null) {
                        tryShowThoughtBubble(a, b, dataAB.getFriendshipScore());
                    }
                }
            }
        }

        // Courtship: cleanup dead partners, check breakups, check new proposals
        courtshipManager.cleanupDeadPartners(settlement.settlers);
        courtshipManager.tickBreakups(internalTick, active, relationships, timedMoodManager);

        // New proposal check on sub-interval
        if (internalTick % (TICK_INTERVAL * CourtshipManager.COURTSHIP_CHECK_INTERVAL) == 0) {
            courtshipManager.tickProposals(internalTick, active, relationships);
        }

        // Drain courtship notifications (breakups and new proposals)
        drainCourtshipNotifications(settlement);

        // Loneliness check each proximity tick
        LonelinessHelper.checkLoneliness(active, courtshipManager, timedMoodManager);

        // Grievance tracking for ramping modifiers
        tickGrievances(active, settlement);
    }

    private void drainCourtshipNotifications(ServerSettlementData settlement) {
        List<String> notifications = courtshipManager.drainNotifications();
        for (int i = 0; i < notifications.size(); i++) {
            notifySettlement(settlement, notifications.get(i));
        }
    }

    private static void notifySettlement(ServerSettlementData settlement, String message) {
        try {
            Server server = settlement.getLevel().getServer();
            if (server == null) return;

            SettlementsWorldData settlementsData = SettlementsWorldData.getSettlementsData(server);
            int settlementID = settlement.uniqueID;

            for (ServerClient client : server.getClients()) {
                int clientSettlement = settlementsData.getSettlementUniqueIDAtTile(
                        client.getLevelIdentifier(),
                        client.playerMob.getTileX(),
                        client.playerMob.getTileY());
                if (clientSettlement == settlementID) {
                    client.sendChatMessage(message);
                }
            }
        } catch (Exception e) {
            // Never break vanilla
        }
    }

    private void processDirectionalInteraction(ActiveSettler observer, ActiveSettler observed, InteractionType interaction) {
        long key = RelationshipPair.pack(observer.mob.getUniqueID(), observed.mob.getUniqueID());
        RelationshipData data = relationships.get(key);
        if (data == null) {
            data = new RelationshipData();
            relationships.put(key, data);
        }

        if (data.isOnCooldown(interaction, internalTick)) {
            return;
        }

        float personalityMod = PersonalityUtil.getDirectionalModifier(
                observer.settler.settlerSeed, observed.settler.settlerSeed);

        // Random variance: even friends can have bad moments, enemies good ones
        float variance = (GameRandom.globalRandom.nextFloat() - 0.5f) * 1.0f; // -0.5 to +0.5

        // Diminishing returns: harder to change score near extremes
        float currentScore = data.getFriendshipScore();
        float damping = 1.0f - Math.abs(currentScore) / 120.0f;

        float delta = (personalityMod * interaction.baseScoreChange + variance) * damping;

        data.adjustFriendshipScore(delta);
        data.setCooldown(interaction, internalTick);
    }

    private void tryShowThoughtBubble(ActiveSettler a, ActiveSettler b, float score) {
        if (!GameRandom.globalRandom.getChance(THOUGHT_BUBBLE_CHANCE)) {
            return;
        }

        try {
            if (a.mob instanceof HumanMob && b.mob instanceof HumanMob) {
                HumanMob humanA = (HumanMob) a.mob;
                HumanMob humanB = (HumanMob) b.mob;

                if (score >= 60) {
                    humanA.showLoveThoughtAbility.runAndSend(2000);
                    humanB.showOtherSettlerThoughtAbility.runAndSend(humanA, 2000);
                } else if (score >= 20) {
                    humanA.showAgreeThoughtAbility.runAndSend(1500);
                    humanB.showOtherSettlerThoughtAbility.runAndSend(humanA, 1500);
                } else if (score <= -60) {
                    humanA.showAngerThoughtAbility.runAndSend(2000);
                    humanB.showDisagreeThoughtAbility.runAndSend(2000);
                } else if (score <= -20) {
                    humanA.showDisagreeThoughtAbility.runAndSend(1500);
                }
            }
        } catch (Exception e) {
            // Never break vanilla
        }
    }

    private void tickGrievances(List<ActiveSettler> active, ServerSettlementData settlement) {
        try {
            ArrayList<LevelSettler> allSettlers = settlement.settlers;

            // --- Misses partner: check if partnered settlers share a room ---
            for (ActiveSettler settler : active) {
                int myID = settler.mob.getUniqueID();
                Partnership p = courtshipManager.getPartnership(myID);
                if (p == null) {
                    missesPartnerSince.remove(myID);
                    continue;
                }

                SettlementBed myBed = settler.settler.getBed();
                if (myBed == null) {
                    missesPartnerSince.remove(myID);
                    continue;
                }

                int partnerID = p.getOtherPartner(myID);
                SettlementBed partnerBed = null;
                for (int i = 0; i < allSettlers.size(); i++) {
                    LevelSettler ls = allSettlers.get(i);
                    if (ls.mobUniqueID == partnerID) {
                        partnerBed = ls.getBed();
                        break;
                    }
                }

                boolean sharesRoom = partnerBed != null
                        && myBed.getRoom() != null
                        && myBed.getRoom() == partnerBed.getRoom();

                if (!sharesRoom) {
                    if (!missesPartnerSince.containsKey(myID)) {
                        missesPartnerSince.put(myID, internalTick);
                    }
                } else {
                    missesPartnerSince.remove(myID);
                }
            }

            // --- Bad neighbors: check if net neighbor score is negative ---
            for (ActiveSettler settler : active) {
                int myID = settler.mob.getUniqueID();
                SettlementBed myBed = settler.settler.getBed();
                if (myBed == null) {
                    badNeighborSince.remove(myID);
                    continue;
                }

                int netScore = 0;
                for (int i = 0; i < allSettlers.size(); i++) {
                    LevelSettler ls = allSettlers.get(i);
                    if (ls.mobUniqueID == myID) continue;
                    SettlementBed otherBed = ls.getBed();
                    if (otherBed == null) continue;

                    int dx = myBed.tileX - otherBed.tileX;
                    int dy = myBed.tileY - otherBed.tileY;
                    if (dx * dx + dy * dy > NEIGHBOR_CHECK_RANGE * NEIGHBOR_CHECK_RANGE) continue;

                    long key = RelationshipPair.pack(myID, ls.mobUniqueID);
                    RelationshipData data = relationships.get(key);
                    float score = (data != null) ? data.getFriendshipScore() : 0;
                    int perNeighbor = (int) (score * 0.10f);
                    perNeighbor = Math.max(-8, Math.min(8, perNeighbor));
                    netScore += perNeighbor;
                }
                netScore = Math.max(-15, Math.min(15, netScore));

                if (netScore < 0) {
                    if (!badNeighborSince.containsKey(myID)) {
                        badNeighborSince.put(myID, internalTick);
                    }
                } else {
                    badNeighborSince.remove(myID);
                }
            }
        } catch (Exception e) {
            // Never break vanilla
        }
    }

    public long getMissesPartnerTicks(int mobID) {
        Long since = missesPartnerSince.get(mobID);
        if (since == null) return 0;
        return Math.max(0, internalTick - since);
    }

    public long getBadNeighborTicks(int mobID) {
        Long since = badNeighborSince.get(mobID);
        if (since == null) return 0;
        return Math.max(0, internalTick - since);
    }

    private static boolean isSitting(HumanMob mob) {
        ObjectUserActive using = mob.getUsingObject();
        if (using == null) return false;
        ObjectEntity entity = using.level.entityManager.getObjectEntity(using.tileX, using.tileY);
        return entity instanceof ChairObjectEntity || entity instanceof BenchObjectEntity;
    }

    /**
     * Processes a conversation interaction between two mobs (called from patch).
     * Both directions get updated. Uses mob seeds from the static cache.
     */
    public void processConversation(int mobA, int mobB) {
        Integer seedA = mobSeeds.get(mobA);
        Integer seedB = mobSeeds.get(mobB);
        if (seedA == null || seedB == null) return;

        processInteractionByID(mobA, seedA, mobB, seedB, InteractionType.CONVERSATION);
        processInteractionByID(mobB, seedB, mobA, seedA, InteractionType.CONVERSATION);
    }

    private void processInteractionByID(int observerID, int observerSeed, int observedID, int observedSeed, InteractionType interaction) {
        long key = RelationshipPair.pack(observerID, observedID);
        RelationshipData data = relationships.get(key);
        if (data == null) {
            data = new RelationshipData();
            relationships.put(key, data);
        }

        if (data.isOnCooldown(interaction, internalTick)) {
            return;
        }

        float personalityMod = PersonalityUtil.getDirectionalModifier(observerSeed, observedSeed);
        float variance = (GameRandom.globalRandom.nextFloat() - 0.5f) * 1.0f;
        float currentScore = data.getFriendshipScore();
        float damping = 1.0f - Math.abs(currentScore) / 120.0f;
        float delta = (personalityMod * interaction.baseScoreChange + variance) * damping;

        data.adjustFriendshipScore(delta);
        data.setCooldown(interaction, internalTick);
    }

    public float getHappinessModifierValue(int mobUniqueID) {
        float totalFriendship = 0.0f;
        int count = 0;

        for (Map.Entry<Long, RelationshipData> entry : relationships.entrySet()) {
            long key = entry.getKey();
            int from = RelationshipPair.unpackFrom(key);

            // Only count outbound scores (how this mob feels about others)
            if (from == mobUniqueID) {
                totalFriendship += entry.getValue().getFriendshipScore();
                count++;
            }
        }

        if (count == 0) {
            return 0.0f;
        }

        float avg = totalFriendship / count;
        float value = avg * HAPPINESS_SCALE;
        return Math.max(-HAPPINESS_CAP, Math.min(HAPPINESS_CAP, value));
    }

    public void addSaveData(SaveData save) {
        SaveData relSave = new SaveData("LIVING_RELATIONSHIPS");
        relSave.addInt("version", SAVE_VERSION);
        relSave.addInt("count", relationships.size());

        int idx = 0;
        for (Map.Entry<Long, RelationshipData> entry : relationships.entrySet()) {
            String prefix = "r" + idx;
            relSave.addLong(prefix + "_key", entry.getKey());
            SaveData pairSave = new SaveData(prefix);
            entry.getValue().addSaveData(pairSave);
            relSave.addSaveData(pairSave);
            idx++;
        }

        courtshipManager.addSaveData(relSave);
        timedMoodManager.addSaveData(relSave);

        // Grievance timestamps
        SaveData grievanceSave = new SaveData("grievances");
        int mpCount = 0;
        for (Map.Entry<Integer, Long> e : missesPartnerSince.entrySet()) {
            grievanceSave.addInt("mp_id_" + mpCount, e.getKey());
            grievanceSave.addLong("mp_tick_" + mpCount, e.getValue());
            mpCount++;
        }
        grievanceSave.addInt("mp_count", mpCount);
        int bnCount = 0;
        for (Map.Entry<Integer, Long> e : badNeighborSince.entrySet()) {
            grievanceSave.addInt("bn_id_" + bnCount, e.getKey());
            grievanceSave.addLong("bn_tick_" + bnCount, e.getValue());
            bnCount++;
        }
        grievanceSave.addInt("bn_count", bnCount);
        relSave.addSaveData(grievanceSave);

        save.addSaveData(relSave);
    }

    public void applyLoadData(LoadData save) {
        relationships.clear();
        LoadData relLoad = save.getFirstLoadDataByName("LIVING_RELATIONSHIPS");
        if (relLoad == null) {
            return;
        }

        int version = relLoad.getInt("version", 1);
        int count = relLoad.getInt("count", 0);

        if (version >= 2) {
            // Directional format — load as-is
            for (int i = 0; i < count; i++) {
                String prefix = "r" + i;
                long key = relLoad.getLong(prefix + "_key", 0L);
                if (key == 0L) continue;

                LoadData pairLoad = relLoad.getFirstLoadDataByName(prefix);
                if (pairLoad == null) continue;

                RelationshipData data = RelationshipData.fromLoadData(pairLoad);
                relationships.put(key, data);
            }
        } else {
            // Version 1: symmetric format — migrate to directional
            for (int i = 0; i < count; i++) {
                String prefix = "r" + i;
                long oldKey = relLoad.getLong(prefix + "_key", 0L);
                if (oldKey == 0L) continue;

                LoadData pairLoad = relLoad.getFirstLoadDataByName(prefix);
                if (pairLoad == null) continue;

                RelationshipData data = RelationshipData.fromLoadData(pairLoad);
                float score = data.getFriendshipScore();

                // Old format used min/max ordering — extract the two IDs
                int idA = (int) (oldKey >> 32);
                int idB = (int) oldKey;

                // Create both directions with the same score
                long keyAB = RelationshipPair.pack(idA, idB);
                long keyBA = RelationshipPair.pack(idB, idA);
                relationships.put(keyAB, new RelationshipData(score));
                relationships.put(keyBA, new RelationshipData(score));
            }
        }

        // v3: load partnerships and moods; v2: they start empty (graceful)
        if (version >= 3) {
            courtshipManager.applyLoadData(relLoad);
            timedMoodManager.applyLoadData(relLoad);
        }

        // v4: load grievance timestamps
        missesPartnerSince.clear();
        badNeighborSince.clear();
        if (version >= 4) {
            LoadData grievanceLoad = relLoad.getFirstLoadDataByName("grievances");
            if (grievanceLoad != null) {
                int mpCount = grievanceLoad.getInt("mp_count", 0);
                for (int i = 0; i < mpCount; i++) {
                    int id = grievanceLoad.getInt("mp_id_" + i, 0);
                    long tick = grievanceLoad.getLong("mp_tick_" + i, 0);
                    if (id != 0) missesPartnerSince.put(id, tick);
                }
                int bnCount = grievanceLoad.getInt("bn_count", 0);
                for (int i = 0; i < bnCount; i++) {
                    int id = grievanceLoad.getInt("bn_id_" + i, 0);
                    long tick = grievanceLoad.getLong("bn_tick_" + i, 0);
                    if (id != 0) badNeighborSince.put(id, tick);
                }
            }
        }
    }

    public List<MobRelationship> getRelationshipsForMob(int mobUniqueID) {
        List<MobRelationship> result = new ArrayList<MobRelationship>();
        try {
            for (Map.Entry<Long, RelationshipData> entry : relationships.entrySet()) {
                long key = entry.getKey();
                int from = RelationshipPair.unpackFrom(key);
                int to = RelationshipPair.unpackTo(key);

                // Only return outbound relationships (how this mob feels about others)
                if (from == mobUniqueID) {
                    result.add(new MobRelationship(to, entry.getValue().getFriendshipScore()));
                }
            }
        } catch (Exception e) {
            // Handle ConcurrentModificationException gracefully
        }
        Collections.sort(result, new Comparator<MobRelationship>() {
            public int compare(MobRelationship a, MobRelationship b) {
                return Float.compare(b.score, a.score);
            }
        });
        return result;
    }

    public boolean isPartner(int mobA, int mobB) {
        return courtshipManager.isPartner(mobA, mobB);
    }

    public CourtshipManager getCourtshipManager() {
        return courtshipManager;
    }

    public TimedMoodManager getTimedMoodManager() {
        return timedMoodManager;
    }

    public Map<Long, RelationshipData> getRelationships() {
        return relationships;
    }

    /**
     * Forces a random courtship in a specific settlement. For debug commands.
     */
    public static String forceRandomCourtship(Server server, int settlementID) {
        RelationshipManager mgr = instances.get(settlementID);
        if (mgr == null) {
            return "No relationship data found for this settlement.";
        }
        SettlementsWorldData settlementsData = SettlementsWorldData.getSettlementsData(server);
        ServerSettlementData settlement = settlementsData.getServerData(settlementID);
        if (settlement == null) {
            return "Settlement not loaded.";
        }
        List<ActiveSettler> active = buildActiveSettlers(settlement);
        return mgr.courtshipManager.forceRandomCourtship(mgr.internalTick, active);
    }

    /**
     * Finds the settlement ID at the player's current position.
     * Returns the settlement uniqueID, or 0 if not standing in a settlement.
     */
    public static int getSettlementIDAtPlayer(Server server, ServerClient serverClient) {
        SettlementsWorldData settlementsData = SettlementsWorldData.getSettlementsData(server);
        return settlementsData.getSettlementUniqueIDAtTile(
                serverClient.getLevelIdentifier(),
                serverClient.playerMob.getTileX(),
                serverClient.playerMob.getTileY());
    }

    /**
     * Builds the active settler list from a settlement (same logic as tickRelationships).
     */
    private static List<ActiveSettler> buildActiveSettlers(ServerSettlementData settlement) {
        List<ActiveSettler> active = new ArrayList<ActiveSettler>();
        for (int i = 0; i < settlement.settlers.size(); i++) {
            LevelSettler ls = settlement.settlers.get(i);
            SettlerMob sm = ls.getMob();
            if (sm == null) continue;
            Mob mob = sm.getMob();
            if (mob == null || mob.removed()) continue;
            if (mob instanceof ElderHumanMob) continue;
            active.add(new ActiveSettler(ls, mob));
        }
        return active;
    }

    public static class MobRelationship {
        public final int otherMobID;
        public final float score;

        public MobRelationship(int otherMobID, float score) {
            this.otherMobID = otherMobID;
            this.score = score;
        }
    }

    static class ActiveSettler {
        final LevelSettler settler;
        final Mob mob;

        ActiveSettler(LevelSettler settler, Mob mob) {
            this.settler = settler;
            this.mob = mob;
        }
    }
}
