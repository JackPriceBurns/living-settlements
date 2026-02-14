package livingsettlements.relationship;

import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;

public class TimedMoodModifier {

    private final String localeKey;
    private final String nameParam;
    private int happiness;
    private int remainingTicks;
    private final int decayInterval;
    private int ticksSinceLastDecay;

    public TimedMoodModifier(String localeKey, String nameParam, int happiness, int remainingTicks, int decayInterval) {
        this.localeKey = localeKey;
        this.nameParam = nameParam;
        this.happiness = happiness;
        this.remainingTicks = remainingTicks;
        this.decayInterval = decayInterval;
        this.ticksSinceLastDecay = 0;
    }

    public void tick() {
        remainingTicks--;
        ticksSinceLastDecay++;
        if (decayInterval > 0 && ticksSinceLastDecay >= decayInterval) {
            ticksSinceLastDecay = 0;
            if (happiness > 0) {
                happiness--;
            } else if (happiness < 0) {
                happiness++;
            }
        }
    }

    public boolean isExpired() {
        return remainingTicks <= 0 || happiness == 0;
    }

    public String getLocaleKey() {
        return localeKey;
    }

    public String getNameParam() {
        return nameParam;
    }

    public int getHappiness() {
        return happiness;
    }

    public int getRemainingTicks() {
        return remainingTicks;
    }

    public void setRemainingTicks(int ticks) {
        this.remainingTicks = ticks;
    }

    // Factory methods

    public static TimedMoodModifier newPartner(String name, float romanticScale) {
        int base = Math.round(12 * romanticScale);
        return new TimedMoodModifier("newpartner", name, base, 600, 50);
    }

    public static TimedMoodModifier rejected(String name, float romanticScale) {
        int base = Math.round(-50 * romanticScale);
        return new TimedMoodModifier("rejected", name, base, 900, 15);
    }

    public static TimedMoodModifier breakup(String name) {
        return new TimedMoodModifier("brokeup", name, -15, 600, 40);
    }

    public static TimedMoodModifier lonely() {
        return new TimedMoodModifier("lonely", null, -4, 20, 0);
    }

    // Save/load

    public void addSaveData(SaveData save, String prefix) {
        save.addUnsafeString(prefix + "_key", localeKey);
        if (nameParam != null) {
            save.addUnsafeString(prefix + "_name", nameParam);
        }
        save.addInt(prefix + "_hap", happiness);
        save.addInt(prefix + "_rem", remainingTicks);
        save.addInt(prefix + "_dec", decayInterval);
        save.addInt(prefix + "_tsd", ticksSinceLastDecay);
    }

    public static TimedMoodModifier fromLoadData(LoadData load, String prefix) {
        String key = load.getUnsafeString(prefix + "_key", null);
        if (key == null) return null;
        String name = load.getUnsafeString(prefix + "_name", null);
        int hap = load.getInt(prefix + "_hap", 0);
        int rem = load.getInt(prefix + "_rem", 0);
        int dec = load.getInt(prefix + "_dec", 0);
        int tsd = load.getInt(prefix + "_tsd", 0);
        TimedMoodModifier mod = new TimedMoodModifier(key, name, hap, rem, dec);
        mod.ticksSinceLastDecay = tsd;
        return mod;
    }
}
