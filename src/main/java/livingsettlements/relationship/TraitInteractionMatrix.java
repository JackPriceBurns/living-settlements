package livingsettlements.relationship;

public class TraitInteractionMatrix {

    // Row = observer trait, Column = observed trait
    // Order: SHY, LOUD, ROMANTIC, GRUMPY, KIND, STOIC, PERFECTIONIST, LAZY, CHEERFUL
    // Matrix mean ~0: personality fully drives positive/negative interactions
    private static final float[][] MATRIX = {
        //       SHY   LOUD   ROM   GRUMP  KIND  STOIC  PERF   LAZY  CHEER
        /*SHY*/  {+0.4f, -0.7f, +0.0f, -0.3f, +0.3f, +0.6f, +0.1f, +0.1f, -0.4f},
        /*LOUD*/ {-0.5f, +0.5f, +0.3f, -0.3f, +0.1f, -0.6f, -0.1f, +0.2f, +0.6f},
        /*ROM*/  {+0.0f, +0.2f, +0.5f, -0.4f, +0.3f, -0.3f, -0.2f, +0.0f, +0.2f},
        /*GRUMP*/{-0.1f, -0.5f, -0.4f, +0.3f, -0.5f, +0.2f, -0.2f, -0.3f, -0.7f},
        /*KIND*/ {+0.3f, -0.2f, +0.3f, -0.3f, +0.5f, +0.1f, +0.2f, -0.3f, +0.3f},
        /*STOIC*/{+0.5f, -0.6f, -0.4f, +0.1f, +0.1f, +0.4f, +0.3f, -0.2f, -0.4f},
        /*PERF*/ {+0.1f, -0.2f, -0.2f, -0.2f, +0.2f, +0.3f, +0.5f, -0.7f, -0.3f},
        /*LAZY*/ {+0.1f, +0.3f, +0.1f, -0.2f, +0.1f, -0.3f, -0.6f, +0.4f, +0.4f},
        /*CHEER*/{-0.2f, +0.5f, +0.3f, -0.7f, +0.4f, -0.4f, -0.2f, +0.3f, +0.5f},
    };

    public static float getInteraction(PersonalityTrait observer, PersonalityTrait observed) {
        return MATRIX[observer.ordinal()][observed.ordinal()];
    }
}
