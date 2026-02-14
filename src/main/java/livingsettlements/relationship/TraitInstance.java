package livingsettlements.relationship;

public class TraitInstance {
    public final PersonalityTrait trait;
    public final float intensity;

    public TraitInstance(PersonalityTrait trait, float intensity) {
        this.trait = trait;
        this.intensity = Math.max(0.3f, Math.min(1.0f, intensity));
    }

    public String getIntensityLabel() {
        if (intensity >= 0.9f) return "Very";
        if (intensity >= 0.7f) return "Strongly";
        if (intensity >= 0.5f) return "Moderately";
        return "Slightly";
    }
}
