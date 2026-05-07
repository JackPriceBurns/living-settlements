package livingsettlements.relationship;

import necesse.entity.mobs.Mob;

public class PendingCourtship {

    public enum Phase {
        APPROACHING,
        CONVERSING,
        RESOLVING
    }

    public final int askerID;
    public final int targetID;
    private Phase phase;
    private final long startTick;
    private int phaseTick;

    // Whether each settler has been locked into the vanilla AI interaction state
    public boolean askerLocked;
    public boolean targetLocked;

    // Direct refs to the locked mobs so locks can still be released when the
    // settler falls out of the active list (e.g. goes to sleep). Without these
    // we'd lose the handle and the AI lock would persist on the blackboard
    // until the world reloads.
    public Mob askerMob;
    public Mob targetMob;

    public static final int APPROACH_TIMEOUT = 120;
    public static final int CONVERSATION_DURATION = 7;
    public static final int RESOLVE_DURATION = 3;

    public PendingCourtship(int askerID, int targetID, long startTick) {
        this.askerID = askerID;
        this.targetID = targetID;
        this.phase = Phase.APPROACHING;
        this.startTick = startTick;
        this.phaseTick = 0;
        this.askerLocked = false;
        this.targetLocked = false;
    }

    public Phase getPhase() {
        return phase;
    }

    public void setPhase(Phase phase) {
        this.phase = phase;
        this.phaseTick = 0;
    }

    public int getPhaseTick() {
        return phaseTick;
    }

    public void incrementPhaseTick() {
        phaseTick++;
    }

    public long getStartTick() {
        return startTick;
    }
}
