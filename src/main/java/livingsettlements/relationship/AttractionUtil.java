package livingsettlements.relationship;

import necesse.engine.util.GameRandom;
import necesse.gfx.HumanGender;

public class AttractionUtil {

    public static SexualPreference getPreference(int settlerSeed) {
        GameRandom random = new GameRandom((long) settlerSeed * 10007L);
        int roll = random.nextInt(100);
        if (roll < 75) return SexualPreference.STRAIGHT;
        if (roll < 90) return SexualPreference.BI;
        return SexualPreference.GAY;
    }

    public static HumanGender getGender(int settlerSeed) {
        GameRandom random = new GameRandom((long) (settlerSeed + 6));
        return random.getOneOfWeighted(HumanGender.class,
                40, HumanGender.MALE, 40, HumanGender.FEMALE, 20, HumanGender.NEUTRAL);
    }

    public static boolean isAttractedTo(int fromSeed, int toSeed) {
        HumanGender fromGender = getGender(fromSeed);
        HumanGender toGender = getGender(toSeed);

        // NEUTRAL gender is universally compatible
        if (fromGender == HumanGender.NEUTRAL || toGender == HumanGender.NEUTRAL) {
            return true;
        }

        SexualPreference pref = getPreference(fromSeed);
        switch (pref) {
            case BI:
                return true;
            case STRAIGHT:
                return fromGender != toGender;
            case GAY:
                return fromGender == toGender;
            default:
                return false;
        }
    }

    public static boolean areMutuallyAttracted(int seedA, int seedB) {
        return isAttractedTo(seedA, seedB) && isAttractedTo(seedB, seedA);
    }
}
