package livingsettlements.relationship;

import java.util.List;
import necesse.entity.mobs.Mob;

public class LonelinessHelper {

    private static final float PROXIMITY_RANGE = 320.0f;
    private static final int PER_COUPLE_DEBUFF = -3;
    private static final int TOTAL_CAP = -8;
    private static final int LONELINESS_DURATION = 20; // ticks (~20 seconds)

    public static void checkLoneliness(List<RelationshipManager.ActiveSettler> active,
                                       CourtshipManager courtshipManager,
                                       TimedMoodManager moodManager) {
        List<Partnership> partnerships = courtshipManager.getPartnerships();
        if (partnerships.isEmpty()) return;

        for (RelationshipManager.ActiveSettler settler : active) {
            int myID = settler.mob.getUniqueID();

            // Skip if already partnered
            if (courtshipManager.getPartnership(myID) != null) continue;

            int debuff = 0;

            for (Partnership p : partnerships) {
                Mob partnerAMob = findMob(p.getPartnerA(), active);
                Mob partnerBMob = findMob(p.getPartnerB(), active);

                if (partnerAMob == null || partnerBMob == null) continue;

                // Both partners must be near each other
                if (!isNear(partnerAMob, partnerBMob)) continue;

                // Both partners must be near the single settler
                if (!isNear(settler.mob, partnerAMob) || !isNear(settler.mob, partnerBMob)) continue;

                debuff += PER_COUPLE_DEBUFF;
                if (debuff <= TOTAL_CAP) {
                    debuff = TOTAL_CAP;
                    break;
                }
            }

            if (debuff < 0) {
                moodManager.addOrRefresh(myID, "lonely", debuff, LONELINESS_DURATION);
            }
        }
    }

    private static boolean isNear(Mob a, Mob b) {
        float dx = a.x - b.x;
        float dy = a.y - b.y;
        return (dx * dx + dy * dy) <= PROXIMITY_RANGE * PROXIMITY_RANGE;
    }

    private static Mob findMob(int mobID, List<RelationshipManager.ActiveSettler> active) {
        for (RelationshipManager.ActiveSettler s : active) {
            if (s.mob.getUniqueID() == mobID) return s.mob;
        }
        return null;
    }
}
