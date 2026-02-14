package livingsettlements.commands;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.commands.CommandLog;
import necesse.engine.commands.ModularChatCommand;
import necesse.engine.commands.PermissionLevel;
import necesse.engine.network.client.Client;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;

public class LivingSettlementsDumpCommand extends ModularChatCommand {

    public LivingSettlementsDumpCommand() {
        super("lsdump", "Dumps all Living Settlements data as JSON to console",
                PermissionLevel.OWNER, true);
    }

    @Override
    public void runModular(Client client, Server server, ServerClient serverClient,
                           Object[] args, String[] errors, CommandLog logs) {
        try {
            String json = RelationshipManager.dumpAllDataJson();
            System.out.println("[LivingSettlements] Data dump:\n" + json);
            logs.addConsole("[LivingSettlements] Data dumped to console.");
            if (serverClient != null) {
                logs.addClient("[LivingSettlements] Data dumped to server console (too large for chat).", serverClient);
            }
        } catch (Exception e) {
            String msg = "[LivingSettlements] Error during dump: " + e.getMessage();
            logs.addConsole(msg);
            if (serverClient != null) {
                logs.addClient(msg, serverClient);
            }
        }
    }
}
