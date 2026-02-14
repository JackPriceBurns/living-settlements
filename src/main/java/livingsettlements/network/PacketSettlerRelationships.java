package livingsettlements.network;

import livingsettlements.ui.ClientRelationshipCache;
import necesse.engine.network.NetworkPacket;
import necesse.engine.network.Packet;
import necesse.engine.network.PacketReader;
import necesse.engine.network.PacketWriter;
import necesse.engine.network.client.Client;

public class PacketSettlerRelationships extends Packet {

    public final int mobID;
    public final String partnerName; // null if no partner
    public final int relationshipCount;
    public final String[] names;
    public final float[] scores;
    public final boolean[] isPartner;

    // Deserialization constructor (required by PacketRegistry)
    public PacketSettlerRelationships(byte[] data) {
        super(data);
        PacketReader reader = new PacketReader(this);
        this.mobID = reader.getNextInt();
        boolean hasPartner = reader.getNextBoolean();
        this.partnerName = hasPartner ? reader.getNextString() : null;
        this.relationshipCount = reader.getNextShortUnsigned();
        this.names = new String[relationshipCount];
        this.scores = new float[relationshipCount];
        this.isPartner = new boolean[relationshipCount];
        for (int i = 0; i < relationshipCount; i++) {
            names[i] = reader.getNextString();
            scores[i] = reader.getNextFloat();
            isPartner[i] = reader.getNextBoolean();
        }
    }

    // Serialization constructor
    public PacketSettlerRelationships(int mobID, String partnerName,
                                      String[] names, float[] scores, boolean[] isPartner) {
        this.mobID = mobID;
        this.partnerName = partnerName;
        this.relationshipCount = names.length;
        this.names = names;
        this.scores = scores;
        this.isPartner = isPartner;

        PacketWriter writer = new PacketWriter(this);
        writer.putNextInt(mobID);
        writer.putNextBoolean(partnerName != null);
        if (partnerName != null) {
            writer.putNextString(partnerName);
        }
        writer.putNextShortUnsigned(relationshipCount);
        for (int i = 0; i < relationshipCount; i++) {
            writer.putNextString(names[i]);
            writer.putNextFloat(scores[i]);
            writer.putNextBoolean(isPartner[i]);
        }
    }

    @Override
    public void processClient(NetworkPacket packet, Client client) {
        ClientRelationshipCache.store(mobID, partnerName, names, scores, isPartner);
    }
}
