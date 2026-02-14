package livingsettlements.patches;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.save.SaveData;
import necesse.level.maps.levelData.settlementData.ServerSettlementData;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = ServerSettlementData.class, name = "addSaveData", arguments = {SaveData.class})
public class SettlementSavePatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This ServerSettlementData settlement, @Advice.Argument(0) SaveData save) {
        try {
            RelationshipManager manager = RelationshipManager.get(settlement.uniqueID);
            if (manager != null) {
                manager.addSaveData(save);
            }
        } catch (Exception e) {
            System.err.println("[LivingSettlements] Error saving relationship data: " + e.getMessage());
        }
    }
}
