package livingsettlements.relationship;

import java.util.ArrayList;
import java.util.List;
import necesse.engine.util.GameRandom;

public class PersonalityUtil {

    private static final PersonalityTrait[] ALL_TRAITS = PersonalityTrait.values();
    private static final float BUDGET = 2.0f;
    private static final float MIN_INTENSITY = 0.3f;
    private static final float MODIFIER_CLAMP = 1.5f;

    public static List<TraitInstance> getTraits(int settlerSeed) {
        GameRandom random = new GameRandom((long) settlerSeed * 7919L);
        List<TraitInstance> traits = new ArrayList<TraitInstance>();

        // Decide 2 or 3 traits (50/50)
        int traitCount = random.getChance(0.5f) ? 2 : 3;

        // Pick traits, avoiding conflicts
        List<PersonalityTrait> available = new ArrayList<PersonalityTrait>();
        for (PersonalityTrait t : ALL_TRAITS) {
            available.add(t);
        }

        List<PersonalityTrait> chosen = new ArrayList<PersonalityTrait>();
        for (int i = 0; i < traitCount && !available.isEmpty(); i++) {
            int idx = random.nextInt(available.size());
            PersonalityTrait pick = available.get(idx);
            chosen.add(pick);

            // Remove the picked trait and all conflicting traits
            List<PersonalityTrait> nextAvailable = new ArrayList<PersonalityTrait>();
            for (PersonalityTrait t : available) {
                if (t != pick && !pick.conflictsWith(t)) {
                    nextAvailable.add(t);
                }
            }
            available = nextAvailable;
        }

        // Distribute budget across chosen traits
        float remaining = BUDGET;
        for (int i = 0; i < chosen.size(); i++) {
            float intensity;
            if (i == chosen.size() - 1) {
                // Last trait gets whatever's left
                intensity = remaining;
            } else {
                // Reserve MIN_INTENSITY for each remaining trait
                int traitsLeft = chosen.size() - i - 1;
                float maxForThis = remaining - (MIN_INTENSITY * traitsLeft);
                // Random intensity between MIN_INTENSITY and maxForThis
                intensity = MIN_INTENSITY + random.getFloatBetween(0.0f, maxForThis - MIN_INTENSITY);
            }
            intensity = Math.max(MIN_INTENSITY, Math.min(1.0f, intensity));
            remaining -= intensity;
            traits.add(new TraitInstance(chosen.get(i), intensity));
        }

        return traits;
    }

    public static float getDirectionalModifier(int fromSeed, int toSeed) {
        List<TraitInstance> observerTraits = getTraits(fromSeed);
        List<TraitInstance> observedTraits = getTraits(toSeed);

        float modifier = 0.0f;
        for (TraitInstance obs : observerTraits) {
            for (TraitInstance target : observedTraits) {
                float base = TraitInteractionMatrix.getInteraction(obs.trait, target.trait);
                modifier += base * obs.intensity * target.intensity;
            }
        }

        return Math.max(-MODIFIER_CLAMP, Math.min(MODIFIER_CLAMP, modifier));
    }
}
