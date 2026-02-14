package livingsettlements.relationship;

import java.util.HashMap;
import java.util.Map;
import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;

public class RelationshipData {
    public static final float MIN_SCORE = -100.0f;
    public static final float MAX_SCORE = 100.0f;

    private float friendshipScore;
    private final Map<InteractionType, Long> cooldowns;

    public RelationshipData() {
        this.friendshipScore = 0.0f;
        this.cooldowns = new HashMap<InteractionType, Long>();
    }

    public RelationshipData(float friendshipScore) {
        this.friendshipScore = clamp(friendshipScore);
        this.cooldowns = new HashMap<InteractionType, Long>();
    }

    public float getFriendshipScore() {
        return friendshipScore;
    }

    public void adjustFriendshipScore(float delta) {
        this.friendshipScore = clamp(this.friendshipScore + delta);
    }

    public boolean isOnCooldown(InteractionType type, long currentTick) {
        Long cooldownEnd = cooldowns.get(type);
        return cooldownEnd != null && currentTick < cooldownEnd;
    }

    public void setCooldown(InteractionType type, long currentTick) {
        cooldowns.put(type, currentTick + type.cooldownTicks);
    }

    public void addSaveData(SaveData save) {
        save.addFloat("friendship", friendshipScore);
    }

    public static RelationshipData fromLoadData(LoadData load) {
        float score = load.getFloat("friendship", 0.0f);
        return new RelationshipData(score);
    }

    private static float clamp(float value) {
        return Math.max(MIN_SCORE, Math.min(MAX_SCORE, value));
    }
}
