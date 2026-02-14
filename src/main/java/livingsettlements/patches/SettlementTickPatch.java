package livingsettlements.patches;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.level.maps.levelData.settlementData.ServerSettlementData;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = ServerSettlementData.class, name = "settlementTick", arguments = {})
public class SettlementTickPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This ServerSettlementData settlement) {
        try {
            RelationshipManager manager = RelationshipManager.getOrCreate(settlement.uniqueID);
            manager.tickRelationships(settlement);
        } catch (Exception e) {
            // Never break vanilla settlement ticking
        }
    }
}
