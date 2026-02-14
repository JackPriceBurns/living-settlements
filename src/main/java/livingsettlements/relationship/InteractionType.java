package livingsettlements.relationship;

public enum InteractionType {
    PROXIMITY(2.5f, 60),
    WORK_TOGETHER(1.5f, 30),
    SITTING_TOGETHER(3.0f, 20),
    BED_PROXIMITY(0.8f, 150),
    CONVERSATION(3.0f, 0);

    public final float baseScoreChange;
    public final int cooldownTicks;

    InteractionType(float baseScoreChange, int cooldownTicks) {
        this.baseScoreChange = baseScoreChange;
        this.cooldownTicks = cooldownTicks;
    }
}
