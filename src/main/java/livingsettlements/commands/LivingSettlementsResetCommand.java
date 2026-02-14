package livingsettlements.commands;

import livingsettlements.relationship.RelationshipManager;
import necesse.engine.commands.CmdParameter;
import necesse.engine.commands.CommandLog;
import necesse.engine.commands.ModularChatCommand;
import necesse.engine.commands.PermissionLevel;
import necesse.engine.commands.parameterHandlers.PresetStringParameterHandler;
import necesse.engine.network.client.Client;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;

public class LivingSettlementsResetCommand extends ModularChatCommand {

    public LivingSettlementsResetCommand() {
        super("lsreset", "Resets Living Settlements data for your current settlement",
                PermissionLevel.OWNER, true,
                new CmdParameter("confirm", new PresetStringParameterHandler("confirm"), true));
    }

    @Override
    public void runModular(Client client, Server server, ServerClient serverClient,
                           Object[] args, String[] errors, CommandLog logs) {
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

        String confirm = args.length > 0 ? (String) args[0] : null;

        if (!"confirm".equals(confirm)) {
            String warn = "[LivingSettlements] This will clear all relationships, partnerships, and timed moods for this settlement. Run /lsreset confirm to proceed.";
            logs.addClient(warn, serverClient);
            return;
        }

        try {
            String result = RelationshipManager.resetSettlement(settlementID);
            String msg = "[LivingSettlements] " + result;
            logs.addConsole(msg);
            logs.addClient(msg, serverClient);
        } catch (Exception e) {
            String msg = "[LivingSettlements] Error during reset: " + e.getMessage();
            logs.addConsole(msg);
            logs.addClient(msg, serverClient);
        }
    }
}
