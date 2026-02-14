package livingsettlements.patches;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.ai.behaviourTree.Blackboard;
import necesse.entity.mobs.ai.behaviourTree.leaves.HumanInteractWithSettlerAINode;
import necesse.entity.mobs.friendly.human.HumanMob;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = HumanInteractWithSettlerAINode.class, name = "tickNode",
        arguments = {HumanMob.class, Blackboard.class})
public class ConversationPatch {

    @Advice.OnMethodEnter
    static HumanMob onEnter(
            @Advice.FieldValue("settlerCurrentlyInteractingWith") HumanMob interactWith,
            @Advice.FieldValue("isControllingInteraction") boolean controlling) {
        // Only track the controlling mob to avoid double-counting;
        // processConversation handles both directions.
        if (interactWith != null && controlling) {
            return interactWith;
        }
        return null;
    }

    @Advice.OnMethodExit
    static void onExit(
            @Advice.Argument(0) HumanMob mob,
            @Advice.Enter HumanMob wasInteractingWith,
            @Advice.FieldValue("settlerCurrentlyInteractingWith") HumanMob nowInteractWith) {
        if (wasInteractingWith != null && nowInteractWith == null) {
            try {
                RelationshipManager mgr = RelationshipManager.getByMobID(mob.getUniqueID());
                if (mgr != null) {
                    mgr.processConversation(mob.getUniqueID(), wasInteractingWith.getUniqueID());
                }
            } catch (Exception e) {
                // Never break vanilla
            }
        }
    }
}
