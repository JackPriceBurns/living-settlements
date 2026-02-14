package livingsettlements.relationship;

public class RelationshipPair {
    public final int from;
    public final int to;
    public final long packedKey;

    public RelationshipPair(int from, int to) {
        this.from = from;
        this.to = to;
        this.packedKey = pack(from, to);
    }

    public static long pack(int from, int to) {
        return ((long) from << 32) | (to & 0xFFFFFFFFL);
    }

    public static long packSymmetric(int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return ((long) lo << 32) | (hi & 0xFFFFFFFFL);
    }

    public static int unpackFrom(long packed) {
        return (int) (packed >> 32);
    }

    public static int unpackTo(long packed) {
        return (int) packed;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(packedKey);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof RelationshipPair)) return false;
        return this.packedKey == ((RelationshipPair) obj).packedKey;
    }

    @Override
    public String toString() {
        return "RelationshipPair[" + from + " -> " + to + "]";
    }
}
