package livingsettlements.commands;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.commands.CommandLog;
import necesse.engine.commands.ModularChatCommand;
import necesse.engine.commands.PermissionLevel;
import necesse.engine.network.client.Client;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;

public class LivingSettlementsCourtCommand extends ModularChatCommand {

    public LivingSettlementsCourtCommand() {
        super("lscourt", "Forces a random courtship event in your current settlement",
                PermissionLevel.OWNER, true);
    }

    @Override
    public void runModular(Client client, Server server, ServerClient serverClient,
                           Object[] args, String[] errors, CommandLog logs) {
        try {
            if (serverClient == null) {
                logs.addConsole("[LivingSettlements] This command must be run by a player.");
                return;
            }

            int settlementID = RelationshipManager.getSettlementIDAtPlayer(server, serverClient);
            if (settlementID == 0) {
                String msg = "[LivingSettlements] You are not standing in a settlement.";
                logs.addClient(msg, serverClient);
                return;
            }

            String result = RelationshipManager.forceRandomCourtship(server, settlementID);
            String msg = "[LivingSettlements] " + result;
            logs.addConsole(msg);
            logs.addClient(msg, serverClient);
        } catch (Exception e) {
            String msg = "[LivingSettlements] Error forcing courtship: " + e.getMessage();
            logs.addConsole(msg);
            if (serverClient != null) {
                logs.addClient(msg, serverClient);
            }
        }
    }
}
