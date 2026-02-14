package livingsettlements.relationship;

import java.util.List;
import necesse.engine.localization.message.LocalMessage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.friendly.human.HappinessModifier;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.level.maps.levelData.settlementData.LevelSettler;
import necesse.level.maps.levelData.settlementData.SettlementBed;
import necesse.level.maps.levelData.settlementData.SettlementRoom;
import necesse.level.maps.levelData.settlementData.settler.SettlerMob;

public class NeighborHappinessHelper {

    // Base caps (used for positive neighbors and during grace period tracking)
    private static final float NEIGHBOR_SCALE = 0.10f;
    private static final int PER_NEIGHBOR_CAP = 8;
    private static final int TOTAL_NEIGHBOR_CAP = 15;
    private static final int NEIGHBOR_RANGE = 15; // tiles

    // Partner modifier
    private static final int PARTNER_HAPPINESS = 8;

    // Grievance ramping
    private static final long GRIEVANCE_GRACE_TICKS = 300;  // 5 min before penalty kicks in

    // Misses partner ramp: starts at -2, grows by -1 every 2 min, caps at -50
    private static final int MISSES_START_PENALTY = -2;
    private static final long MISSES_RAMP_INTERVAL = 120;
    private static final int MISSES_CAP = -50;

    // Bad neighbor ramp: per-neighbor and total caps grow over time
    private static final long NEIGHBOR_RAMP_INTERVAL = 180;  // caps grow every 3 min
    private static final int MAX_PER_NEIGHBOR_CAP = 20;
    private static final int MAX_TOTAL_NEIGHBOR_CAP = 45;

    public static void addNeighborModifiers(HumanMob mob, List<HappinessModifier> modifiers, RelationshipManager manager) {
        try {
            if (mob.levelSettler == null || mob.levelSettler.data == null) return;

            SettlementBed myBed = mob.levelSettler.getBed();
            if (myBed == null) return;

            int myID = mob.getUniqueID();

            // --- Neighbor modifier ---
            long neighborElapsed = manager.getBadNeighborTicks(myID);

            // Dynamic caps that grow over time (only for negative side)
            int dynamicPerCap = PER_NEIGHBOR_CAP;
            int dynamicTotalCap = TOTAL_NEIGHBOR_CAP;
            boolean pastNeighborGrace = neighborElapsed > GRIEVANCE_GRACE_TICKS;
            if (pastNeighborGrace) {
                long rampTicks = neighborElapsed - GRIEVANCE_GRACE_TICKS;
                int escalation = (int) (rampTicks / NEIGHBOR_RAMP_INTERVAL);
                dynamicPerCap = Math.min(PER_NEIGHBOR_CAP + escalation, MAX_PER_NEIGHBOR_CAP);
                dynamicTotalCap = Math.min(TOTAL_NEIGHBOR_CAP + escalation * 2, MAX_TOTAL_NEIGHBOR_CAP);
            }

            int neighborTotal = 0;
            for (SettlementBed bed : mob.levelSettler.data.getBeds()) {
                if (bed == myBed) continue;
                LevelSettler otherSettler = bed.getSettler();
                if (otherSettler == null) continue;

                // Check tile distance
                int dx = myBed.tileX - bed.tileX;
                int dy = myBed.tileY - bed.tileY;
                if (dx * dx + dy * dy > NEIGHBOR_RANGE * NEIGHBOR_RANGE) continue;

                // This bed is close enough — they are a neighbor
                SettlerMob sm = otherSettler.getMob();
                if (sm == null) continue;
                Mob otherMob = sm.getMob();
                if (otherMob == null) continue;

                // Directional: how I feel about them
                long key = RelationshipPair.pack(myID, otherMob.getUniqueID());
                RelationshipData data = manager.getRelationships().get(key);
                float score = (data != null) ? data.getFriendshipScore() : 0.0f;

                int perNeighbor = (int) (score * NEIGHBOR_SCALE);
                if (perNeighbor < 0) {
                    // During grace period, suppress negative neighbor effects
                    if (!pastNeighborGrace) {
                        perNeighbor = 0;
                    } else {
                        perNeighbor = Math.max(perNeighbor, -dynamicPerCap);
                    }
                } else {
                    perNeighbor = Math.min(perNeighbor, PER_NEIGHBOR_CAP);
                }
                neighborTotal += perNeighbor;
            }

            if (neighborTotal < 0) {
                neighborTotal = Math.max(neighborTotal, -dynamicTotalCap);
            } else {
                neighborTotal = Math.min(neighborTotal, TOTAL_NEIGHBOR_CAP);
            }

            if (neighborTotal != 0) {
                String key = neighborTotal > 0 ? "likesneighbors" : "dislikesneighbors";
                modifiers.add(new HappinessModifier(neighborTotal,
                        new LocalMessage("livingsettlements", key)));
            }

            // --- Partner modifier ---
            addPartnerModifier(mob, modifiers, manager, myBed);

        } catch (Exception e) {
            // Never break vanilla happiness calculation
        }
    }

    private static void addPartnerModifier(HumanMob mob, List<HappinessModifier> modifiers,
                                           RelationshipManager manager, SettlementBed myBed) {
        int myID = mob.getUniqueID();
        SettlementRoom myRoom = myBed.getRoom();

        // Use persistent partnership state
        CourtshipManager courtship = manager.getCourtshipManager();
        Partnership partnership = courtship.getPartnership(myID);
        if (partnership == null) return;

        int partnerID = partnership.getOtherPartner(myID);

        // Find their bed/room and name
        String partnerName = null;
        SettlementRoom partnerRoom = null;

        for (int i = 0; i < mob.levelSettler.data.settlers.size(); i++) {
            LevelSettler ls = mob.levelSettler.data.settlers.get(i);
            if (ls.mobUniqueID == partnerID) {
                SettlementBed partnerBed = ls.getBed();
                if (partnerBed != null) {
                    partnerRoom = partnerBed.getRoom();
                }
                SettlerMob sm = ls.getMob();
                if (sm != null) {
                    Mob partnerMob = sm.getMob();
                    if (partnerMob != null) {
                        partnerName = partnerMob.getDisplayName();
                    }
                }
                break;
            }
        }

        if (partnerName == null) {
            partnerName = "Settler #" + partnerID;
        }

        boolean sameRoom = (myRoom != null && partnerRoom != null && myRoom == partnerRoom);

        if (sameRoom) {
            modifiers.add(new HappinessModifier(PARTNER_HAPPINESS,
                    new LocalMessage("livingsettlements", "sleepingwithpartner", "name", partnerName)));
        } else {
            // Ramping penalty: grace period, then escalates over time
            long elapsed = manager.getMissesPartnerTicks(myID);
            if (elapsed > GRIEVANCE_GRACE_TICKS) {
                long rampTicks = elapsed - GRIEVANCE_GRACE_TICKS;
                int penalty = MISSES_START_PENALTY - (int) (rampTicks / MISSES_RAMP_INTERVAL);
                penalty = Math.max(penalty, MISSES_CAP);
                modifiers.add(new HappinessModifier(penalty,
                        new LocalMessage("livingsettlements", "missespartner", "name", partnerName)));
            }
            // During grace period: no modifier shown (settler hasn't noticed yet)
        }
    }
}
