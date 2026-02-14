package livingsettlements;

import livingsettlements.commands.LivingSettlementsCourtCommand;
import livingsettlements.commands.LivingSettlementsDumpCommand;
import livingsettlements.commands.LivingSettlementsResetCommand;
import livingsettlements.network.PacketSettlerRelationships;
import necesse.engine.commands.CommandsManager;
import necesse.engine.modLoader.annotations.ModEntry;
import necesse.engine.registries.PacketRegistry;

@ModEntry
public class LivingSettlementsMod {

    public void preInit() {
    }

    public void init() {
        PacketRegistry.registerPacket(PacketSettlerRelationships.class);

        CommandsManager.registerServerCommand(new LivingSettlementsResetCommand());
        CommandsManager.registerServerCommand(new LivingSettlementsDumpCommand());
        CommandsManager.registerServerCommand(new LivingSettlementsCourtCommand());

        System.out.println("[LivingSettlements] Mod loaded");
    }

    public void initResources() {
    }

    public void postInit() {
    }

    public void dispose() {
    }
}
