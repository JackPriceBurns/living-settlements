package livingsettlements.relationship;

import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;

public class Partnership {

    private final int partnerA; // canonical: lower ID
    private final int partnerB; // canonical: higher ID
    private final long formationTick;
    private int lowScoreTicksA;
    private int lowScoreTicksB;

    public Partnership(int idA, int idB, long formationTick) {
        // Canonical ordering: lower ID first
        if (idA <= idB) {
            this.partnerA = idA;
            this.partnerB = idB;
        } else {
            this.partnerA = idB;
            this.partnerB = idA;
        }
        this.formationTick = formationTick;
        this.lowScoreTicksA = 0;
        this.lowScoreTicksB = 0;
    }

    public boolean involves(int mobID) {
        return partnerA == mobID || partnerB == mobID;
    }

    public int getOtherPartner(int mobID) {
        if (mobID == partnerA) return partnerB;
        if (mobID == partnerB) return partnerA;
        return -1;
    }

    public int getPartnerA() {
        return partnerA;
    }

    public int getPartnerB() {
        return partnerB;
    }

    public long getFormationTick() {
        return formationTick;
    }

    public int getLowScoreTicksA() {
        return lowScoreTicksA;
    }

    public int getLowScoreTicksB() {
        return lowScoreTicksB;
    }

    public void incrementLowScoreTicksA() {
        lowScoreTicksA++;
    }

    public void incrementLowScoreTicksB() {
        lowScoreTicksB++;
    }

    public void resetLowScoreTicksA() {
        lowScoreTicksA = 0;
    }

    public void resetLowScoreTicksB() {
        lowScoreTicksB = 0;
    }

    // Save/load

    public void addSaveData(SaveData save, String prefix) {
        save.addInt(prefix + "_a", partnerA);
        save.addInt(prefix + "_b", partnerB);
        save.addLong(prefix + "_tick", formationTick);
        save.addInt(prefix + "_lowA", lowScoreTicksA);
        save.addInt(prefix + "_lowB", lowScoreTicksB);
    }

    public static Partnership fromLoadData(LoadData load, String prefix) {
        int a = load.getInt(prefix + "_a", 0);
        int b = load.getInt(prefix + "_b", 0);
        long tick = load.getLong(prefix + "_tick", 0L);
        if (a == 0 && b == 0) return null;
        Partnership p = new Partnership(a, b, tick);
        p.lowScoreTicksA = load.getInt(prefix + "_lowA", 0);
        p.lowScoreTicksB = load.getInt(prefix + "_lowB", 0);
        return p;
    }
}
