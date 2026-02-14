package livingsettlements.relationship;

public enum SexualPreference {
    STRAIGHT("pref_straight"),
    GAY("pref_gay"),
    BI("pref_bi");

    public final String localeKey;

    SexualPreference(String localeKey) {
        this.localeKey = localeKey;
    }
}
