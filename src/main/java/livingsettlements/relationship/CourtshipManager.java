package livingsettlements.relationship;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;
import necesse.engine.util.GameMath;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.ai.behaviourTree.event.AIEvent;
import necesse.entity.mobs.ai.behaviourTree.event.SettlerInteractReqestAIEvent;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.gfx.forms.components.FormExpressionWheel;
import necesse.level.maps.levelData.settlementData.LevelSettler;

public class CourtshipManager {

    // Thresholds
    public static final int ASK_THRESHOLD = 75;
    public static final int ACCEPT_THRESHOLD = 60;
    public static final int ROMANTIC_ASK_THRESHOLD = 65;
    public static final int ROMANTIC_ACCEPT_THRESHOLD = 50;

    // Ranges — vanilla interaction range is 48px
    public static final float APPROACH_RANGE = 48.0f;

    // Cooldowns (in settlement ticks = seconds)
    public static final int PAIR_REJECTION_COOLDOWN = 600;
    public static final int GLOBAL_COURTSHIP_COOLDOWN = 300;

    // Breakup
    public static final int BREAKUP_SCORE_THRESHOLD = 20;
    public static final int BREAKUP_SUSTAINED_TICKS = 300;

    // Rejection penalty
    public static final int REJECTION_SCORE_DROP = 15;

    // Courtship check interval (in TICK_INTERVAL units)
    public static final int COURTSHIP_CHECK_INTERVAL = 30;

    // State
    private final List<Partnership> partnerships;
    private PendingCourtship activeCourtship;
    private final Map<Long, Long> pairRejectionCooldowns;   // directional packed key → expiry tick
    private final Map<Integer, Long> globalCourtshipCooldowns; // mobID → expiry tick
    private final List<String> pendingNotifications;

    public CourtshipManager() {
        this.partnerships = new ArrayList<Partnership>();
        this.activeCourtship = null;
        this.pairRejectionCooldowns = new HashMap<Long, Long>();
        this.globalCourtshipCooldowns = new HashMap<Integer, Long>();
        this.pendingNotifications = new ArrayList<String>();
    }

    public List<String> drainNotifications() {
        if (pendingNotifications.isEmpty()) return Collections.emptyList();
        List<String> result = new ArrayList<String>(pendingNotifications);
        pendingNotifications.clear();
        return result;
    }

    // --- Partnership queries ---

    public Partnership getPartnership(int mobID) {
        for (Partnership p : partnerships) {
            if (p.involves(mobID)) return p;
        }
        return null;
    }

    public boolean isPartner(int mobA, int mobB) {
        Partnership p = getPartnership(mobA);
        return p != null && p.involves(mobB);
    }

    public List<Partnership> getPartnerships() {
        return partnerships;
    }

    // --- Main tick methods (called from RelationshipManager) ---

    public void tickActiveCourtship(long currentTick, List<RelationshipManager.ActiveSettler> active,
                                    Map<Long, RelationshipData> relationships, TimedMoodManager moodManager) {
        if (activeCourtship == null) return;

        try {
            Mob askerMob = findMob(activeCourtship.askerID, active);
            Mob targetMob = findMob(activeCourtship.targetID, active);

            // Keep the stored refs fresh while the mobs are active so cancelCourtship
            // can release locks even if a settler later sleeps and disappears from
            // the active list.
            if (askerMob != null) activeCourtship.askerMob = askerMob;
            if (targetMob != null) activeCourtship.targetMob = targetMob;

            // If either settler is gone, cancel and release locks
            if (askerMob == null || targetMob == null) {
                cancelCourtship();
                return;
            }

            // If target got partnered by someone else during approach
            if (getPartnership(activeCourtship.targetID) != null) {
                cancelCourtship();
                return;
            }

            switch (activeCourtship.getPhase()) {
                case APPROACHING:
                    tickApproaching(askerMob, targetMob, currentTick);
                    break;
                case CONVERSING:
                    tickConversing(askerMob, targetMob);
                    break;
                case RESOLVING:
                    tickResolving(askerMob, targetMob, currentTick, active, relationships, moodManager);
                    break;
            }
        } catch (Exception e) {
            // Never break vanilla — cancel courtship on error, release locks
            try {
                cancelCourtship();
            } catch (Exception e2) {
                activeCourtship = null;
            }
        }
    }

    public void tickProposals(long currentTick, List<RelationshipManager.ActiveSettler> active,
                              Map<Long, RelationshipData> relationships) {
        if (activeCourtship != null) return;
        if (active.size() < 2) return;

        for (RelationshipManager.ActiveSettler settler : active) {
            int askerID = settler.mob.getUniqueID();
            int askerSeed = settler.settler.settlerSeed;

            // Skip if already partnered
            if (getPartnership(askerID) != null) continue;

            // Skip if on global cooldown
            Long globalCD = globalCourtshipCooldowns.get(askerID);
            if (globalCD != null && currentTick < globalCD) continue;

            // Find best candidate
            float bestScore = 0;
            RelationshipManager.ActiveSettler bestCandidate = null;

            for (RelationshipManager.ActiveSettler other : active) {
                int targetID = other.mob.getUniqueID();
                if (targetID == askerID) continue;

                // Skip if target already partnered
                if (getPartnership(targetID) != null) continue;

                // Check mutual attraction
                int targetSeed = other.settler.settlerSeed;
                if (!AttractionUtil.areMutuallyAttracted(askerSeed, targetSeed)) continue;

                // Check pair rejection cooldown
                long pairKey = RelationshipPair.pack(askerID, targetID);
                Long pairCD = pairRejectionCooldowns.get(pairKey);
                if (pairCD != null && currentTick < pairCD) continue;

                // Check asker's outbound score
                long relKey = RelationshipPair.pack(askerID, targetID);
                RelationshipData data = relationships.get(relKey);
                if (data == null) continue;

                float score = data.getFriendshipScore();
                float threshold = getAskThreshold(askerSeed);
                if (score >= threshold && score > bestScore) {
                    bestScore = score;
                    bestCandidate = other;
                }
            }

            if (bestCandidate != null) {
                startCourtship(askerID, bestCandidate.mob.getUniqueID(), currentTick,
                               settler.mob, bestCandidate.mob);
                // Only one courtship attempt per check cycle
                return;
            }
        }
    }

    public void tickBreakups(long currentTick, List<RelationshipManager.ActiveSettler> active,
                             Map<Long, RelationshipData> relationships, TimedMoodManager moodManager) {
        Iterator<Partnership> it = partnerships.iterator();
        while (it.hasNext()) {
            Partnership p = it.next();
            int idA = p.getPartnerA();
            int idB = p.getPartnerB();

            // Check A's score toward B
            long keyAB = RelationshipPair.pack(idA, idB);
            RelationshipData dataAB = relationships.get(keyAB);
            float scoreAB = (dataAB != null) ? dataAB.getFriendshipScore() : 0;

            if (scoreAB < BREAKUP_SCORE_THRESHOLD) {
                p.incrementLowScoreTicksA();
            } else {
                p.resetLowScoreTicksA();
            }

            // Check B's score toward A
            long keyBA = RelationshipPair.pack(idB, idA);
            RelationshipData dataBA = relationships.get(keyBA);
            float scoreBA = (dataBA != null) ? dataBA.getFriendshipScore() : 0;

            if (scoreBA < BREAKUP_SCORE_THRESHOLD) {
                p.incrementLowScoreTicksB();
            } else {
                p.resetLowScoreTicksB();
            }

            // If either has sustained low score, break up
            if (p.getLowScoreTicksA() >= BREAKUP_SUSTAINED_TICKS || p.getLowScoreTicksB() >= BREAKUP_SUSTAINED_TICKS) {
                it.remove();
                executeBreakup(idA, idB, active, moodManager);
            }
        }
    }

    public void cleanupDeadPartners(List<LevelSettler> roster) {
        // Check against the full settlement roster, not the active list —
        // active excludes sleeping/unloaded settlers, which would wrongly
        // delete partnerships every time a partner goes to bed.
        Iterator<Partnership> it = partnerships.iterator();
        while (it.hasNext()) {
            Partnership p = it.next();
            boolean aFound = false;
            boolean bFound = false;
            for (LevelSettler ls : roster) {
                if (ls.mobUniqueID == p.getPartnerA()) aFound = true;
                if (ls.mobUniqueID == p.getPartnerB()) bFound = true;
                if (aFound && bFound) break;
            }
            if (!aFound || !bFound) {
                it.remove();
            }
        }
    }

    // --- Phase handlers ---

    private void tickApproaching(Mob askerMob, Mob targetMob, long currentTick) {
        activeCourtship.incrementPhaseTick();

        // Start following on first tick
        if (activeCourtship.getPhaseTick() == 1) {
            try {
                askerMob.setFollowing(targetMob, true);
                if (askerMob instanceof HumanMob) {
                    ((HumanMob) askerMob).showOtherSettlerThoughtAbility.runAndSend(targetMob, 2000);
                }
            } catch (Exception e) {
                // Ignore
            }
        }

        // Check if close enough
        float dx = askerMob.x - targetMob.x;
        float dy = askerMob.y - targetMob.y;
        float distSq = dx * dx + dy * dy;

        if (distSq <= APPROACH_RANGE * APPROACH_RANGE) {
            // Close enough — stop following
            try {
                askerMob.setFollowing(null, true);
            } catch (Exception e) {
                // Ignore
            }

            // Lock asker into interaction state (target already locked in startCourtship).
            // Same caveat as startCourtship: only flag askerLocked if our request took.
            activeCourtship.askerLocked = lockSettlerInteraction(askerMob, targetMob);

            // Sync positions and face each other
            try {
                askerMob.sendMovementPacket(false);
                targetMob.sendMovementPacket(false);
                faceEachOther(askerMob, targetMob);
            } catch (Exception e) {
                // Ignore
            }

            activeCourtship.setPhase(PendingCourtship.Phase.CONVERSING);
            return;
        }

        // Timeout check
        if (activeCourtship.getPhaseTick() >= PendingCourtship.APPROACH_TIMEOUT) {
            globalCourtshipCooldowns.put(activeCourtship.askerID, currentTick + GLOBAL_COURTSHIP_COOLDOWN);
            cancelCourtship();
        }
    }

    private void tickConversing(Mob askerMob, Mob targetMob) {
        activeCourtship.incrementPhaseTick();
        int tick = activeCourtship.getPhaseTick();

        try {
            // Keep facing each other each tick
            faceEachOther(askerMob, targetMob);

            if (tick == 1) {
                // Sync positions, asker thinks about target
                askerMob.sendMovementPacket(false);
                targetMob.sendMovementPacket(false);
                if (askerMob instanceof HumanMob) {
                    ((HumanMob) askerMob).showOtherSettlerThoughtAbility.runAndSend(targetMob, 6000);
                }
            } else if (tick == 3) {
                // Target reacts — intrigued
                if (targetMob instanceof HumanMob) {
                    ((HumanMob) targetMob).showLoveThoughtAbility.runAndSend(6000);
                    ((HumanMob) targetMob).startExpressionAbility.runAndSend(
                            FormExpressionWheel.Expression.SURPRISED, 6000);
                }
            } else if (tick == 5) {
                // Asker declares feelings
                if (askerMob instanceof HumanMob) {
                    ((HumanMob) askerMob).showLoveThoughtAbility.runAndSend(6000);
                    ((HumanMob) askerMob).startExpressionAbility.runAndSend(
                            FormExpressionWheel.Expression.SURPRISED, 6000);
                }
            }
        } catch (Exception e) {
            // Ignore thought bubble errors
        }

        if (tick >= PendingCourtship.CONVERSATION_DURATION) {
            activeCourtship.setPhase(PendingCourtship.Phase.RESOLVING);
        }
    }

    private void tickResolving(Mob askerMob, Mob targetMob, long currentTick,
                               List<RelationshipManager.ActiveSettler> active,
                               Map<Long, RelationshipData> relationships, TimedMoodManager moodManager) {
        activeCourtship.incrementPhaseTick();

        // Only resolve on first tick of this phase
        if (activeCourtship.getPhaseTick() == 1) {
            int targetID = activeCourtship.targetID;
            int askerID = activeCourtship.askerID;
            int targetSeed = findSeed(targetID, active);

            // Check target's outbound score toward asker
            long relKey = RelationshipPair.pack(targetID, askerID);
            RelationshipData data = relationships.get(relKey);
            float targetScore = (data != null) ? data.getFriendshipScore() : 0;

            float acceptThreshold = getAcceptThreshold(targetSeed);
            boolean accepted = targetScore >= acceptThreshold;

            if (accepted) {
                resolveAccepted(askerMob, targetMob, currentTick, active, moodManager);
            } else {
                resolveRejected(askerMob, targetMob, currentTick, active, relationships, moodManager);
            }
        }

        if (activeCourtship != null && activeCourtship.getPhaseTick() >= PendingCourtship.RESOLVE_DURATION) {
            // Release both settlers from interaction lock
            releaseSettlerInteraction(askerMob);
            releaseSettlerInteraction(targetMob);
            activeCourtship = null;
        }
    }

    private void resolveAccepted(Mob askerMob, Mob targetMob, long currentTick,
                                 List<RelationshipManager.ActiveSettler> active, TimedMoodManager moodManager) {
        int askerID = activeCourtship.askerID;
        int targetID = activeCourtship.targetID;

        // Thought bubbles + expressions
        try {
            if (askerMob instanceof HumanMob) {
                ((HumanMob) askerMob).showLoveThoughtAbility.runAndSend(6000);
                ((HumanMob) askerMob).startExpressionAbility.runAndSend(
                        FormExpressionWheel.Expression.SURPRISED, 6000);
            }
            if (targetMob instanceof HumanMob) {
                ((HumanMob) targetMob).showLoveThoughtAbility.runAndSend(6000);
                ((HumanMob) targetMob).startExpressionAbility.runAndSend(
                        FormExpressionWheel.Expression.SURPRISED, 6000);
            }
        } catch (Exception e) {
            // Ignore
        }

        // Create partnership
        Partnership partnership = new Partnership(askerID, targetID, currentTick);
        partnerships.add(partnership);

        // Mood buffs
        int askerSeed = findSeed(askerID, active);
        int targetSeed = findSeed(targetID, active);
        float askerRomanticScale = getRomanticScale(askerSeed);
        float targetRomanticScale = getRomanticScale(targetSeed);

        String askerName = (askerMob != null) ? askerMob.getDisplayName() : "Someone";
        String targetName = (targetMob != null) ? targetMob.getDisplayName() : "Someone";

        moodManager.addModifier(askerID, TimedMoodModifier.newPartner(targetName, askerRomanticScale));
        moodManager.addModifier(targetID, TimedMoodModifier.newPartner(askerName, targetRomanticScale));

        pendingNotifications.add(askerName + " and " + targetName + " are now partners!");

        // Set global cooldown on asker
        globalCourtshipCooldowns.put(askerID, currentTick + GLOBAL_COURTSHIP_COOLDOWN);
    }

    private void resolveRejected(Mob askerMob, Mob targetMob, long currentTick,
                                 List<RelationshipManager.ActiveSettler> active,
                                 Map<Long, RelationshipData> relationships, TimedMoodManager moodManager) {
        int askerID = activeCourtship.askerID;
        int targetID = activeCourtship.targetID;

        // Thought bubbles + expressions
        try {
            if (askerMob instanceof HumanMob) {
                ((HumanMob) askerMob).showDisagreeThoughtAbility.runAndSend(6000);
                ((HumanMob) askerMob).startExpressionAbility.runAndSend(
                        FormExpressionWheel.Expression.SAD, 6000);
            }
        } catch (Exception e) {
            // Ignore
        }

        // Score drop on asker's outbound score toward target
        long relKey = RelationshipPair.pack(askerID, targetID);
        RelationshipData data = relationships.get(relKey);
        if (data != null) {
            data.adjustFriendshipScore(-REJECTION_SCORE_DROP);
        }

        // Mood debuff on asker
        int askerSeed = findSeed(askerID, active);
        float romanticScale = getRomanticScale(askerSeed);
        String targetName = (targetMob != null) ? targetMob.getDisplayName() : "Someone";
        String askerName = (askerMob != null) ? askerMob.getDisplayName() : "Someone";
        moodManager.addModifier(askerID, TimedMoodModifier.rejected(targetName, romanticScale));

        pendingNotifications.add(targetName + " rejected " + askerName + ".");

        // Cooldowns
        long pairKey = RelationshipPair.pack(askerID, targetID);
        pairRejectionCooldowns.put(pairKey, currentTick + PAIR_REJECTION_COOLDOWN);
        globalCourtshipCooldowns.put(askerID, currentTick + GLOBAL_COURTSHIP_COOLDOWN);
    }

    // --- Breakup ---

    private void executeBreakup(int idA, int idB,
                                List<RelationshipManager.ActiveSettler> active, TimedMoodManager moodManager) {
        Mob mobA = findMob(idA, active);
        Mob mobB = findMob(idB, active);

        String nameA = (mobA != null) ? mobA.getDisplayName() : "Someone";
        String nameB = (mobB != null) ? mobB.getDisplayName() : "Someone";

        moodManager.addModifier(idA, TimedMoodModifier.breakup(nameB));
        moodManager.addModifier(idB, TimedMoodModifier.breakup(nameA));

        pendingNotifications.add(nameA + " and " + nameB + " broke up.");

        // Anger thought bubbles + expressions (no AI lock for breakups)
        try {
            if (mobA instanceof HumanMob) {
                ((HumanMob) mobA).showAngerThoughtAbility.runAndSend(6000);
                ((HumanMob) mobA).startExpressionAbility.runAndSend(
                        FormExpressionWheel.Expression.ANGRY, 6000);
            }
            if (mobB instanceof HumanMob) {
                ((HumanMob) mobB).showAngerThoughtAbility.runAndSend(6000);
                ((HumanMob) mobB).startExpressionAbility.runAndSend(
                        FormExpressionWheel.Expression.ANGRY, 6000);
            }
        } catch (Exception e) {
            // Ignore
        }
    }

    // --- Vanilla AI interaction helpers ---

    /**
     * Locks a settler into the vanilla interaction state by submitting a
     * SettlerInteractReqestAIEvent to their AI blackboard. This makes them
     * stop moving and refuse other interaction requests.
     *
     * Returns true if the lock was actually taken. Returns false if the
     * settler was already locked (vanilla interaction in progress, or a
     * stale lock from another courtship) — in that case we did not take
     * ownership and must not later release someone else's lock.
     */
    private boolean lockSettlerInteraction(Mob settler, Mob otherSettler) {
        try {
            if (settler instanceof HumanMob && otherSettler instanceof HumanMob) {
                HumanMob humanSettler = (HumanMob) settler;
                HumanMob humanOther = (HumanMob) otherSettler;
                SettlerInteractReqestAIEvent event = new SettlerInteractReqestAIEvent(humanOther);
                humanSettler.ai.blackboard.submitEvent("humanInteractRequest", event);
                return event.accepted;
            }
        } catch (Exception e) {
            // Ignore — settler may not have the AI node registered
        }
        return false;
    }

    /**
     * Releases a settler from the vanilla interaction state by submitting
     * the humanInteractionEnded event to their AI blackboard.
     */
    private void releaseSettlerInteraction(Mob settler) {
        try {
            if (settler instanceof HumanMob) {
                ((HumanMob) settler).ai.blackboard.submitEvent("humanInteractionEnded", new AIEvent());
            }
        } catch (Exception e) {
            // Ignore
        }
    }

    /**
     * Makes two mobs face each other using setFacingDir with normalized direction vectors.
     */
    private void faceEachOther(Mob a, Mob b) {
        try {
            Point2D.Float dir = GameMath.normalize(b.x - a.x, b.y - a.y);
            a.setFacingDir(dir.x, dir.y);
            b.setFacingDir(-dir.x, -dir.y);
        } catch (Exception e) {
            // Ignore — e.g. if mobs are at same position
        }
    }

    // --- Public force-start (for debug commands) ---

    /**
     * Forces a courtship between two settlers, bypassing all eligibility checks.
     * Returns a description of what happened, or an error message.
     */
    public String forceCourtship(int askerID, int targetID, long currentTick,
                                 List<RelationshipManager.ActiveSettler> active) {
        if (activeCourtship != null) {
            return "A courtship is already in progress (asker=" + activeCourtship.askerID
                    + ", target=" + activeCourtship.targetID + "). Wait for it to finish.";
        }

        Mob askerMob = findMob(askerID, active);
        Mob targetMob = findMob(targetID, active);
        if (askerMob == null) return "Asker mob not found (ID " + askerID + ")";
        if (targetMob == null) return "Target mob not found (ID " + targetID + ")";

        startCourtship(askerID, targetID, currentTick, askerMob, targetMob);
        return "Forced courtship: " + askerMob.getDisplayName() + " -> " + targetMob.getDisplayName();
    }

    /**
     * Picks two random unpartnered settlers from the active list and forces a courtship.
     * Returns a description of what happened, or an error message.
     */
    public String forceRandomCourtship(long currentTick, List<RelationshipManager.ActiveSettler> active) {
        if (activeCourtship != null) {
            return "A courtship is already in progress (asker=" + activeCourtship.askerID
                    + ", target=" + activeCourtship.targetID + "). Wait for it to finish.";
        }

        List<RelationshipManager.ActiveSettler> eligible = new ArrayList<RelationshipManager.ActiveSettler>();
        for (RelationshipManager.ActiveSettler s : active) {
            if (getPartnership(s.mob.getUniqueID()) == null) {
                eligible.add(s);
            }
        }

        if (eligible.size() < 2) {
            return "Not enough unpartnered settlers (" + eligible.size() + " found, need 2)";
        }

        java.util.Collections.shuffle(eligible);
        RelationshipManager.ActiveSettler asker = eligible.get(0);
        RelationshipManager.ActiveSettler target = eligible.get(1);

        startCourtship(asker.mob.getUniqueID(), target.mob.getUniqueID(), currentTick,
                       asker.mob, target.mob);
        return "Forced courtship: " + asker.mob.getDisplayName() + " -> " + target.mob.getDisplayName();
    }

    // --- Helpers ---

    private void startCourtship(int askerID, int targetID, long currentTick,
                                Mob askerMob, Mob targetMob) {
        activeCourtship = new PendingCourtship(askerID, targetID, currentTick);
        activeCourtship.askerMob = askerMob;
        activeCourtship.targetMob = targetMob;

        // Lock target into interaction state immediately so they stop and wait.
        // Only flag targetLocked when the request was actually accepted —
        // otherwise the target was already locked by something else and we
        // must not release that foreign lock when this courtship cancels.
        activeCourtship.targetLocked = lockSettlerInteraction(targetMob, askerMob);

        String askerName = (askerMob != null) ? askerMob.getDisplayName() : "Someone";
        String targetName = (targetMob != null) ? targetMob.getDisplayName() : "Someone";
        pendingNotifications.add(askerName + " is approaching " + targetName + "...");
    }

    private void cancelCourtship() {
        if (activeCourtship == null) return;

        // Use stored refs so we can release locks even if a settler is sleeping
        // and has fallen out of the active list. Without this the AI lock would
        // persist on the blackboard and the settler would be stuck — frozen by
        // HumanInteractWithSettlerAINode — until the world reloads.
        Mob askerMob = activeCourtship.askerMob;
        Mob targetMob = activeCourtship.targetMob;

        // Clear following on asker
        if (askerMob != null) {
            try {
                askerMob.setFollowing(null, true);
            } catch (Exception e) {
                // Ignore
            }
        }

        // Release AI interaction locks. releaseSettlerInteraction is null-safe.
        if (activeCourtship.targetLocked) {
            releaseSettlerInteraction(targetMob);
        }
        if (activeCourtship.askerLocked) {
            releaseSettlerInteraction(askerMob);
        }

        activeCourtship = null;
    }

    private float getAskThreshold(int seed) {
        float romantic = getRomanticIntensity(seed);
        if (romantic > 0) {
            // Interpolate between ROMANTIC_ASK_THRESHOLD and ASK_THRESHOLD based on intensity
            return ROMANTIC_ASK_THRESHOLD + (ASK_THRESHOLD - ROMANTIC_ASK_THRESHOLD) * (1.0f - romantic);
        }
        return ASK_THRESHOLD;
    }

    private float getAcceptThreshold(int seed) {
        float romantic = getRomanticIntensity(seed);
        if (romantic > 0) {
            return ROMANTIC_ACCEPT_THRESHOLD + (ACCEPT_THRESHOLD - ROMANTIC_ACCEPT_THRESHOLD) * (1.0f - romantic);
        }
        return ACCEPT_THRESHOLD;
    }

    private float getRomanticIntensity(int seed) {
        List<TraitInstance> traits = PersonalityUtil.getTraits(seed);
        for (TraitInstance ti : traits) {
            if (ti.trait == PersonalityTrait.ROMANTIC) {
                return ti.intensity;
            }
        }
        return 0;
    }

    private float getRomanticScale(int seed) {
        float intensity = getRomanticIntensity(seed);
        return 1.0f + intensity * 0.5f;
    }

    private Mob findMob(int mobID, List<RelationshipManager.ActiveSettler> active) {
        for (RelationshipManager.ActiveSettler s : active) {
            if (s.mob.getUniqueID() == mobID) return s.mob;
        }
        return null;
    }

    private int findSeed(int mobID, List<RelationshipManager.ActiveSettler> active) {
        for (RelationshipManager.ActiveSettler s : active) {
            if (s.mob.getUniqueID() == mobID) return s.settler.settlerSeed;
        }
        return 0;
    }

    // --- Save/load ---

    public void addSaveData(SaveData save) {
        save.addInt("partnership_count", partnerships.size());
        for (int i = 0; i < partnerships.size(); i++) {
            partnerships.get(i).addSaveData(save, "p" + i);
        }
    }

    public void applyLoadData(LoadData load) {
        partnerships.clear();
        int count = load.getInt("partnership_count", 0);
        for (int i = 0; i < count; i++) {
            Partnership p = Partnership.fromLoadData(load, "p" + i);
            if (p != null) {
                partnerships.add(p);
            }
        }
    }

    public PendingCourtship getActiveCourtship() {
        return activeCourtship;
    }
}
