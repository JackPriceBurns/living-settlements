package livingsettlements.relationship;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import necesse.engine.save.LoadData;
import necesse.engine.save.SaveData;

public class TimedMoodManager {

    private final Map<Integer, List<TimedMoodModifier>> modifiers;

    public TimedMoodManager() {
        this.modifiers = new HashMap<Integer, List<TimedMoodModifier>>();
    }

    public void addModifier(int mobID, TimedMoodModifier mod) {
        List<TimedMoodModifier> list = modifiers.get(mobID);
        if (list == null) {
            list = new ArrayList<TimedMoodModifier>();
            modifiers.put(mobID, list);
        }
        list.add(mod);
    }

    public void addOrRefresh(int mobID, String localeKey, int happiness, int durationTicks) {
        List<TimedMoodModifier> list = modifiers.get(mobID);
        if (list != null) {
            for (TimedMoodModifier mod : list) {
                if (mod.getLocaleKey().equals(localeKey)) {
                    mod.setRemainingTicks(durationTicks);
                    return;
                }
            }
        }
        addModifier(mobID, new TimedMoodModifier(localeKey, null, happiness, durationTicks, 0));
    }

    public void tick() {
        Iterator<Map.Entry<Integer, List<TimedMoodModifier>>> mapIt = modifiers.entrySet().iterator();
        while (mapIt.hasNext()) {
            Map.Entry<Integer, List<TimedMoodModifier>> entry = mapIt.next();
            List<TimedMoodModifier> list = entry.getValue();
            Iterator<TimedMoodModifier> it = list.iterator();
            while (it.hasNext()) {
                TimedMoodModifier mod = it.next();
                mod.tick();
                if (mod.isExpired()) {
                    it.remove();
                }
            }
            if (list.isEmpty()) {
                mapIt.remove();
            }
        }
    }

    public List<TimedMoodModifier> getModifiers(int mobID) {
        List<TimedMoodModifier> list = modifiers.get(mobID);
        if (list == null) return new ArrayList<TimedMoodModifier>();
        return list;
    }

    public int getTotalHappiness(int mobID) {
        List<TimedMoodModifier> list = modifiers.get(mobID);
        if (list == null) return 0;
        int total = 0;
        for (TimedMoodModifier mod : list) {
            total += mod.getHappiness();
        }
        return total;
    }

    public Map<Integer, List<TimedMoodModifier>> getAllEntries() {
        return modifiers;
    }

    public int totalModifierCount() {
        int count = 0;
        for (List<TimedMoodModifier> list : modifiers.values()) {
            count += list.size();
        }
        return count;
    }

    public void clearAll() {
        modifiers.clear();
    }

    // Save/load

    public void addSaveData(SaveData save) {
        int mobCount = 0;
        for (Map.Entry<Integer, List<TimedMoodModifier>> entry : modifiers.entrySet()) {
            List<TimedMoodModifier> list = entry.getValue();
            if (list.isEmpty()) continue;

            String mobPrefix = "mood_m" + mobCount;
            save.addInt(mobPrefix + "_id", entry.getKey());
            save.addInt(mobPrefix + "_count", list.size());

            for (int i = 0; i < list.size(); i++) {
                list.get(i).addSaveData(save, mobPrefix + "_" + i);
            }
            mobCount++;
        }
        save.addInt("mood_mob_count", mobCount);
    }

    public void applyLoadData(LoadData load) {
        modifiers.clear();
        int mobCount = load.getInt("mood_mob_count", 0);
        for (int m = 0; m < mobCount; m++) {
            String mobPrefix = "mood_m" + m;
            int mobID = load.getInt(mobPrefix + "_id", 0);
            int count = load.getInt(mobPrefix + "_count", 0);

            for (int i = 0; i < count; i++) {
                TimedMoodModifier mod = TimedMoodModifier.fromLoadData(load, mobPrefix + "_" + i);
                if (mod != null && !mod.isExpired()) {
                    addModifier(mobID, mod);
                }
            }
        }
    }
}
