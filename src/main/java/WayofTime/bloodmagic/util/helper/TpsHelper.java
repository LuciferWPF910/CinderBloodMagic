package WayofTime.bloodmagic.util.helper;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.FMLCommonHandler;

/**
 * [ LUCI CODE ]
 * Lets costly work, such as rituals, sit out while the server is lagging.
 * The server's average is worked out once per tick, however many rituals ask for it. Server thread only.
 */
public final class TpsHelper {

    /*
     * MIN_TPS     below this, work that checks isTpsAcceptable is skipped
     * MAX_TPS     what a server without lag runs at
     * NS_TO_MS    the server keeps its tick times in nanoseconds
     */
    private static final double MIN_TPS = 16.0D;
    private static final double MAX_TPS = 20.0D;
    private static final double NS_TO_MS = 1.0E-6D;

    private static int checkedTick = -1;
    private static double tps = MAX_TPS;

    private TpsHelper() {
    }

    public static boolean isTpsAcceptable() {
        return getTps() >= MIN_TPS;
    }

    /** The average of the last 100 ticks, at most 20. Also 20 while there is nothing to measure yet. */
    public static double getTps() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null)
            return MAX_TPS;

        int tick = server.getTickCounter();
        if (tick != checkedTick) {
            checkedTick = tick;
            tps = measure(server.tickTimeArray);
        }
        return tps;
    }

    private static double measure(long[] tickTimes) {
        if (tickTimes == null || tickTimes.length == 0)
            return MAX_TPS;

        double mspt = MathHelper.average(tickTimes) * NS_TO_MS;
        return mspt <= 0.0D ? MAX_TPS : Math.min(1000.0D / mspt, MAX_TPS);
    }
}
