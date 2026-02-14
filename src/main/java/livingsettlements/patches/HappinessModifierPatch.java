package livingsettlements.patches;

import java.util.List;
import livingsettlements.relationship.NeighborHappinessHelper;
import livingsettlements.relationship.RelationshipManager;
import livingsettlements.relationship.TimedMoodManager;
import livingsettlements.relationship.TimedMoodModifier;
import necesse.engine.localization.message.LocalMessage;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.friendly.human.HappinessModifier;
import necesse.entity.mobs.friendly.human.HumanMob;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = HumanMob.class, name = "getHappinessModifiers", arguments = {})
public class HappinessModifierPatch {

    @SuppressWarnings("unchecked")
    @Advice.OnMethodExit
    static void onExit(@Advice.This HumanMob mob, @Advice.Return(readOnly = false) List<HappinessModifier> modifiers) {
        try {
            if (mob.levelSettler == null) return;

            int settlementID = mob.levelSettler.data.uniqueID;
            RelationshipManager manager = RelationshipManager.get(settlementID);
            if (manager == null) return;

            float value = manager.getHappinessModifierValue(mob.getUniqueID());
            int happiness = Math.round(value);
            if (happiness != 0) {
                String key = happiness > 0 ? "goodrelationships" : "badrelationships";
                modifiers.add(new HappinessModifier(happiness,
                        new LocalMessage("livingsettlements", key)));
            }

            NeighborHappinessHelper.addNeighborModifiers(mob, modifiers, manager);

            // Timed mood modifiers
            TimedMoodManager moods = manager.getTimedMoodManager();
            List<TimedMoodModifier> timedMods = moods.getModifiers(mob.getUniqueID());
            for (TimedMoodModifier mod : timedMods) {
                if (mod.getHappiness() == 0) continue;
                String nameParam = mod.getNameParam();
                if (nameParam != null) {
                    modifiers.add(new HappinessModifier(mod.getHappiness(),
                            new LocalMessage("livingsettlements", mod.getLocaleKey(), "name", nameParam)));
                } else {
                    modifiers.add(new HappinessModifier(mod.getHappiness(),
                            new LocalMessage("livingsettlements", mod.getLocaleKey())));
                }
            }
        } catch (Exception e) {
            // Never break vanilla happiness calculation
        }
    }
}
