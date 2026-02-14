package livingsettlements.ui;

import java.util.HashMap;
import java.util.Map;

public class ClientRelationshipCache {

    private static final Map<Integer, CachedData> cache = new HashMap<Integer, CachedData>();

    public static void store(int mobID, String partnerName,
                             String[] names, float[] scores, boolean[] isPartner) {
        cache.put(mobID, new CachedData(partnerName, names, scores, isPartner));
    }

    public static CachedData get(int mobID) {
        return cache.get(mobID);
    }

    public static class CachedData {
        public final String partnerName;
        public final String[] names;
        public final float[] scores;
        public final boolean[] isPartner;

        public CachedData(String partnerName, String[] names, float[] scores, boolean[] isPartner) {
            this.partnerName = partnerName;
            this.names = names;
            this.scores = scores;
            this.isPartner = isPartner;
        }
    }
}
