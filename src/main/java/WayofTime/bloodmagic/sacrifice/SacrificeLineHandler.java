package WayofTime.bloodmagic.sacrifice;

import WayofTime.bloodmagic.BloodMagic;
import WayofTime.bloodmagic.ConfigHandler;
import WayofTime.bloodmagic.altar.IBloodAltar;
import WayofTime.bloodmagic.event.SacrificeKnifeUsedEvent;
import WayofTime.bloodmagic.item.ItemSacrificialDagger;
import WayofTime.bloodmagic.network.BloodMagicPacketHandler;
import WayofTime.bloodmagic.network.SacrificeLinePacketProcessor;
import WayofTime.bloodmagic.util.BMLog;
import WayofTime.bloodmagic.util.DamageSourceBloodMagic;
import WayofTime.bloodmagic.util.helper.PlayerSacrificeHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * The timed cut of the Sacrificial Dagger, server side.
 * <p>
 * A line runs for lineMs. Pressing the button again as it crosses the mark cuts, once per line; the line
 * always runs to its end, so cutting early or badly never buys a faster next cut. If the button is down when
 * the line ends and nothing was cut, a plain cut is made. A line that passes with neither ends the sacrifice
 * and costs nothing.
 * <p>
 * The client says when the button went down, because it knows what the player saw. That is accepted to within
 * TOLERANCE_MS of the server's own clock. Everything else (the mark, the health, the LP, the pace) is decided here.
 * <p>
 * Server thread only. Sessions end on logout, death, dimension change, Soul Fray or when the dagger is put away.
 */
@Mod.EventBusSubscriber(modid = BloodMagic.MODID)
public final class SacrificeLineHandler {

    /*
     * TOLERANCE_MS   most the client and the server may disagree about a press
     * GRACE_MS       how long after a line ended its press may still arrive
     * MARK_MIN/MAX   where the centre of the mark may lie on the line
     * ERROR_GAP_MS   time between two error messages in the log
     */
    private static final int TOLERANCE_MS = 200;
    private static final int GRACE_MS = 250;
    private static final float MARK_MIN = 0.45F;
    private static final float MARK_MAX = 0.82F;
    private static final long ERROR_GAP_MS = 30000L;

    private static final class Session {
        final Random random = new Random();
        boolean running;
        int index;
        long start;
        float mark;
        float nextMark;
        float afterMark;
        /** This line's cut is made. */
        boolean cut;
        /** The line ended with nothing done; its press may still be on the way until this time. */
        long closeAt;
        /** No new sacrifice before this time, so putting the dagger away does not shorten a line. */
        long busyUntil;

        float roll() {
            return MARK_MIN + random.nextFloat() * (MARK_MAX - MARK_MIN);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Players whose current use of the dagger is a plain hold, not an incense sacrifice. */
    private static final Set<UUID> HOLDS = new HashSet<>();
    private static long lastError;

    private SacrificeLineHandler() {
    }

    // Holding

    public static void beginHold(EntityPlayer player) {
        HOLDS.add(player.getUniqueID());
    }

    /** Ends the player's plain hold. True if there was one: letting go must then not start the incense sacrifice. */
    public static boolean endHold(EntityPlayer player) {
        return HOLDS.remove(player.getUniqueID());
    }

    private static boolean isHolding(EntityPlayer player) {
        return HOLDS.contains(player.getUniqueID()) && player.isHandActive() && isTimed(player, player.getActiveItemStack());
    }

    // Messages from the client

    /** The first click: starts a line. */
    public static void onStart(EntityPlayerMP player) {
        if (!canSacrifice(player)) {
            send(player, SacrificeLinePacketProcessor.ended(SacrificeLinePacketProcessor.REFUSED));
            return;
        }

        long now = now();
        Session session = SESSIONS.computeIfAbsent(player.getUniqueID(), id -> new Session());
        // the client may see a line end a moment before this side does
        boolean over = session.running && !session.cut && now - session.start >= ConfigHandler.sacrifice.lineMs - TOLERANCE_MS;
        if (session.running ? !over : now < session.busyUntil) {
            send(player, SacrificeLinePacketProcessor.ended(SacrificeLinePacketProcessor.REFUSED));
            return;
        }

        session.running = true;
        session.index++;
        session.start = now;
        session.mark = session.roll();
        session.nextMark = session.roll();
        session.afterMark = session.roll();
        session.cut = false;
        session.closeAt = 0L;
        send(player, SacrificeLinePacketProcessor.started(session.index, session.mark, session.nextMark));
    }

    /** A click while a line runs. index = which line, pressedMs = how far into it the button went down. */
    public static void onPress(EntityPlayerMP player, int line, int pressedMs) {
        Session session = SESSIONS.get(player.getUniqueID());
        if (session == null || !session.running || session.cut || line != session.index || !canSacrifice(player))
            return;

        int lineMs = ConfigHandler.sacrifice.lineMs;
        long here = now() - session.start;
        long at = Math.max(here - TOLERANCE_MS, Math.min(here + TOLERANCE_MS, pressedMs));
        float position = Math.max(0F, Math.min(1F, at / (float) lineMs));
        cut(player, session, CutResult.judge(position, session.mark, (float) ConfigHandler.sacrifice.goldWidth, (float) ConfigHandler.sacrifice.goodWidth));
        if (session.closeAt != 0L && session.running) {
            session.closeAt = 0L;
            nextLine(session, now());
        }
    }

    // Tick

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty())
            return;

        long now = now();
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null)
            return;

        for (Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            Session session = entry.getValue();
            if (!session.running) {
                if (now >= session.busyUntil)
                    it.remove();
                continue;
            }

            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            try {
                tick(player, session, now);
            } catch (Exception e) {
                stop(player, session);
                logError("Sacrificial Dagger line failed for " + player.getName(), e);
            }
        }
    }

    private static void tick(EntityPlayerMP player, Session session, long now) {
        if (!canSacrifice(player)) {
            stop(player, session);
            return;
        }
        if (session.closeAt != 0L) {
            if (now >= session.closeAt)
                stop(player, session);
            return;
        }
        if (now - session.start < ConfigHandler.sacrifice.lineMs)
            return;

        if (!session.cut && isHolding(player))
            cut(player, session, CutResult.HELD);

        if (!session.running)
            return;
        if (session.cut)
            nextLine(session, now);
        else
            session.closeAt = now + GRACE_MS;
    }

    private static void nextLine(Session session, long now) {
        int lineMs = ConfigHandler.sacrifice.lineMs;
        session.index++;
        session.start += lineMs;
        // after a long server stall, carry on from now rather than rushing through the missed lines
        if (now - session.start > lineMs)
            session.start = now;
        session.mark = session.nextMark;
        session.nextMark = session.afterMark;
        session.afterMark = session.roll();
        session.cut = false;
    }

    private static void stop(EntityPlayerMP player, Session session) {
        session.running = false;
        session.closeAt = 0L;
        session.busyUntil = session.start + ConfigHandler.sacrifice.lineMs;
        send(player, SacrificeLinePacketProcessor.ended(session.index));
    }

    // The cut

    private static void cut(EntityPlayerMP player, Session session, CutResult result) {
        session.cut = true;
        int filled = sacrifice(player, result);
        send(player, SacrificeLinePacketProcessor.cut(session.index, session.nextMark, session.afterMark, result, filled));
        if (!player.isEntityAlive())
            stop(player, session);
    }

    /**
     * Takes the health and fills the altar, by the same rules as the original dagger.
     *
     * @return LP the altar gained, or -1 without an altar
     */
    private static int sacrifice(EntityPlayerMP player, CutResult result) {
        int cost = ConfigHandler.sacrifice.cutHealth;
        float health = player.getHealth();
        float given = Math.min(cost, health);
        int lp = (int) Math.round(given * ConfigHandler.values.sacrificialDaggerConversion * result.getMultiplier());

        SacrificeKnifeUsedEvent event = new SacrificeKnifeUsedEvent(player, true, true, Math.round(given), lp);
        if (MinecraftForge.EVENT_BUS.post(event))
            return 0;

        if (event.shouldDrainHealth) {
            DamageSourceBloodMagic source = DamageSourceBloodMagic.INSTANCE;
            player.hurtResistantTime = 0;
            if (Math.ceil(health - cost) <= 0) {
                player.attackEntityFrom(source, Float.MAX_VALUE);
            } else {
                float damage = ForgeHooks.onLivingDamage(player, source, cost);
                player.getCombatTracker().trackDamage(source, health, damage);
                player.setHealth(Math.max(player.getHealth() - cost, 0.001F));
            }
        }
        if (!event.shouldFillAltar)
            return 0;

        player.world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.5F, 2.6F + (player.world.rand.nextFloat() - player.world.rand.nextFloat()) * 0.8F);

        IBloodAltar altar = PlayerSacrificeHelper.getAltar(player.world, player.getPosition());
        if (altar == null)
            return -1;

        int before = altar.getCurrentBlood();
        altar.sacrificialDaggerCall(event.lpAdded, false);
        int filled = altar.getCurrentBlood() - before;
        altar.startCycle();
        return Math.max(0, filled);
    }

    // Checks and clean-up

    private static boolean canSacrifice(EntityPlayerMP player) {
        return player.isEntityAlive() && !player.isSpectator() && !PlayerSacrificeHelper.hasSoulFray(player)
                && (isTimed(player, player.getHeldItemMainhand()) || isTimed(player, player.getHeldItem(EnumHand.OFF_HAND)));
    }

    private static boolean isTimed(EntityPlayer player, ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemSacrificialDagger && ((ItemSacrificialDagger) stack.getItem()).isTimed(stack, player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.player.getUniqueID());
        HOLDS.remove(event.player.getUniqueID());
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        HOLDS.remove(event.player.getUniqueID());
        Session session = SESSIONS.get(event.player.getUniqueID());
        if (session != null && session.running && event.player instanceof EntityPlayerMP)
            stop((EntityPlayerMP) event.player, session);
    }

    private static void send(EntityPlayerMP player, SacrificeLinePacketProcessor message) {
        if (player.connection != null)
            BloodMagicPacketHandler.sendTo(message, player);
    }

    private static long now() {
        return System.nanoTime() / 1000000L;
    }

    public static void logError(String message, Exception e) {
        long now = now();
        if (lastError != 0L && now - lastError < ERROR_GAP_MS)
            return;
        lastError = now;
        BMLog.DEFAULT.error(message, e);
    }
}
