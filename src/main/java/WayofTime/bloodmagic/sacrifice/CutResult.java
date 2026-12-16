package WayofTime.bloodmagic.sacrifice;

import WayofTime.bloodmagic.ConfigHandler;

/**
 * How a cut with the Sacrificial Dagger was made, and where on the line it counts as what.
 * Used by the server to decide and by the client to show the result at once.
 */
public enum CutResult {
    HELD,
    MISS,
    GOOD,
    GOLD,
    ;

    private static final CutResult[] VALUES = values();

    /**
     * @param position  where the line was when the button went down, 0 to 1
     * @param mark      centre of the mark, 0 to 1
     * @param goldWidth width of the gold part
     * @param goodWidth width of the whole mark
     */
    public static CutResult judge(float position, float mark, float goldWidth, float goodWidth) {
        float off = Math.abs(position - mark);
        if (off <= goldWidth / 2F)
            return GOLD;
        return off <= goodWidth / 2F ? GOOD : MISS;
    }

    /** LP multiplier from the server's config. */
    public double getMultiplier() {
        switch (this) {
            case GOLD:
                return ConfigHandler.sacrifice.goldMultiplier;
            case GOOD:
                return ConfigHandler.sacrifice.goodMultiplier;
            case MISS:
                return ConfigHandler.sacrifice.missMultiplier;
            default:
                return ConfigHandler.sacrifice.heldMultiplier;
        }
    }

    public static CutResult byId(int id) {
        return id < 0 || id >= VALUES.length ? HELD : VALUES[id];
    }
}
