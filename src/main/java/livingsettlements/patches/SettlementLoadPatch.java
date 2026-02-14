package livingsettlements.patches;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.save.LoadData;
import necesse.engine.world.OneWorldMigration;
import necesse.level.maps.levelData.settlementData.ServerSettlementData;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(
        target = ServerSettlementData.class,
        name = "applyLoadData",
        arguments = {LoadData.class, OneWorldMigration.class, int.class, int.class}
)
public class SettlementLoadPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This ServerSettlementData settlement, @Advice.Argument(0) LoadData save) {
        try {
            RelationshipManager manager = RelationshipManager.getOrCreate(settlement.uniqueID);
            manager.applyLoadData(save);
        } catch (Exception e) {
            System.err.println("[LivingSettlements] Error loading relationship data: " + e.getMessage());
        }
    }
}
