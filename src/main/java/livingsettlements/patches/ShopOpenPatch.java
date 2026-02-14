package livingsettlements.patches;

import java.util.List;
import livingsettlements.network.PacketSettlerRelationships;
import livingsettlements.relationship.CourtshipManager;
import livingsettlements.relationship.Partnership;
import livingsettlements.relationship.RelationshipManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;
import necesse.entity.mobs.friendly.human.humanShop.HumanShop;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = HumanShop.class, name = "getOpenShopPacket",
        arguments = {Server.class, ServerClient.class})
public class ShopOpenPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This HumanShop mob,
                       @Advice.Argument(1) ServerClient client) {
        try {
            int mobID = mob.getUniqueID();
            RelationshipManager manager = RelationshipManager.getByMobID(mobID);
            if (manager == null) return;

            // Build partner info
            CourtshipManager courtship = manager.getCourtshipManager();
            Partnership partnership = courtship.getPartnership(mobID);
            String partnerName = null;
            if (partnership != null) {
                int partnerID = partnership.getOtherPartner(mobID);
                partnerName = RelationshipManager.getMobName(partnerID);
                if (partnerName == null) partnerName = "Settler #" + partnerID;
            }

            // Build relationship list
            List<RelationshipManager.MobRelationship> rels = manager.getRelationshipsForMob(mobID);
            String[] names = new String[rels.size()];
            float[] scores = new float[rels.size()];
            boolean[] isPartner = new boolean[rels.size()];

            for (int i = 0; i < rels.size(); i++) {
                RelationshipManager.MobRelationship rel = rels.get(i);
                String name = RelationshipManager.getMobName(rel.otherMobID);
                if (name == null) name = "Settler #" + rel.otherMobID;
                names[i] = name;
                scores[i] = rel.score;
                isPartner[i] = manager.isPartner(mobID, rel.otherMobID);
            }

            client.sendPacket(new PacketSettlerRelationships(mobID, partnerName, names, scores, isPartner));
        } catch (Exception e) {
            // Never break vanilla
        }
    }
}
