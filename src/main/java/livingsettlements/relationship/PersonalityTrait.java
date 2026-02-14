package livingsettlements.relationship;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum PersonalityTrait {
    SHY("shy"),
    LOUD("loud"),
    ROMANTIC("romantic"),
    GRUMPY("grumpy"),
    KIND("kind"),
    STOIC("stoic"),
    PERFECTIONIST("perfectionist"),
    LAZY("lazy"),
    CHEERFUL("cheerful");

    public final String localeKey;

    PersonalityTrait(String localeKey) {
        this.localeKey = localeKey;
    }

    private static final Set<PersonalityTrait> SHY_CONFLICTS = EnumSet.of(LOUD);
    private static final Set<PersonalityTrait> LOUD_CONFLICTS = EnumSet.of(SHY);
    private static final Set<PersonalityTrait> GRUMPY_CONFLICTS = EnumSet.of(KIND, CHEERFUL);
    private static final Set<PersonalityTrait> KIND_CONFLICTS = EnumSet.of(GRUMPY);
    private static final Set<PersonalityTrait> CHEERFUL_CONFLICTS = EnumSet.of(GRUMPY);
    private static final Set<PersonalityTrait> PERFECTIONIST_CONFLICTS = EnumSet.of(LAZY);
    private static final Set<PersonalityTrait> LAZY_CONFLICTS = EnumSet.of(PERFECTIONIST);

    public boolean conflictsWith(PersonalityTrait other) {
        return getConflicts().contains(other);
    }

    private Set<PersonalityTrait> getConflicts() {
        switch (this) {
            case SHY: return SHY_CONFLICTS;
            case LOUD: return LOUD_CONFLICTS;
            case GRUMPY: return GRUMPY_CONFLICTS;
            case KIND: return KIND_CONFLICTS;
            case CHEERFUL: return CHEERFUL_CONFLICTS;
            case PERFECTIONIST: return PERFECTIONIST_CONFLICTS;
            case LAZY: return LAZY_CONFLICTS;
            default: return Collections.emptySet();
        }
    }
}
