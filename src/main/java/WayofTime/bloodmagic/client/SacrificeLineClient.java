package WayofTime.bloodmagic.client;

import WayofTime.bloodmagic.BloodMagic;
import WayofTime.bloodmagic.ConfigHandler;
import WayofTime.bloodmagic.item.ItemSacrificialDagger;
import WayofTime.bloodmagic.network.BloodMagicPacketHandler;
import WayofTime.bloodmagic.network.SacrificeLinePacketProcessor;
import WayofTime.bloodmagic.network.SacrificePressPacketProcessor;
import WayofTime.bloodmagic.sacrifice.CutResult;
import WayofTime.bloodmagic.util.helper.PlayerSacrificeHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * The player's side of the Sacrificial Dagger's timed cut (see SacrificeLineHandler). Keeps the line running
 * smoothly between messages and shows a press's result at once; the server's answer then confirms it.
 * Drawn by ElementSacrificeLine.
 */
@Mod.EventBusSubscriber(modid = BloodMagic.MODID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class SacrificeLineClient {

    /*
     * EDGE_KEEP_MS    a button press seen this long ago still counts for the click the game reports now
     * START_WAIT_MS   a started line the server does not answer is dropped after this
     * CUT_PARTICLES / GOLD_PARTICLES   drops of blood per cut, and extra on gold
     */
    private static final long EDGE_KEEP_MS = 120L;
    private static final long START_WAIT_MS = 3000L;
    private static final int CUT_PARTICLES = 8;
    private static final int GOLD_PARTICLES = 14;
    /** Marks are kept for this many lines (a power of two). */
    private static final int MARKS = 4;

    private static boolean running;
    private static boolean confirmed;
    private static int line;
    private static long start;
    private static long firstStart;
    private static long busyUntil;
    private static boolean cut;
    private static float cutAt;

    private static final float[] MARK = new float[MARKS];
    private static final int[] MARK_LINE = new int[MARKS];

    private static int lineMs = 1100;
    private static float goldWidth = 0.06F;
    private static float goodWidth = 0.16F;
    private static int cutHealth = 8;

    private static CutResult lastResult;
    private static int lastResultLine;
    private static int lastFilled;
    private static boolean filledKnown;
    private static long lastResultAt;
    private static long endedAt;

    private static boolean buttonDown;
    private static long buttonAt;

    private SacrificeLineClient() {
    }

    // What the HUD reads

    public static long now() {
        return System.nanoTime() / 1000000L;
    }

    public static boolean isRunning() {
        return running;
    }

    /** Place on the line, 0 to 1. */
    public static float getPosition(long now) {
        return Math.max(0F, Math.min(1F, (now - start) / (float) lineMs));
    }

    /** Centre of this line's mark, or below 0 while it is not known yet. */
    public static float getMark() {
        int slot = line & MARKS - 1;
        return confirmed && MARK_LINE[slot] == line ? MARK[slot] : -1F;
    }

    public static float getGoldWidth() {
        return goldWidth;
    }

    public static float getGoodWidth() {
        return goodWidth;
    }

    /** True once this line's cut is made; getCutPosition is where. */
    public static boolean isCut() {
        return cut;
    }

    public static float getCutPosition() {
        return cutAt;
    }

    /** The last cut, or null. */
    public static CutResult getLastResult() {
        return lastResult;
    }

    public static long getLastResultAge(long now) {
        return now - lastResultAt;
    }

    /** True once the server said how much the altar gained. */
    public static boolean isFilledKnown() {
        return filledKnown;
    }

    /** LP gained by the last cut, 0 if the altar took nothing, -1 without an altar. */
    public static int getLastFilled() {
        return lastFilled;
    }

    public static long getEndedAge(long now) {
        return now - endedAt;
    }

    public static boolean isNextCutDeadly(EntityPlayer player) {
        return Math.ceil(player.getHealth() - cutHealth) <= 0;
    }

    // The click

    /** The game reports a click with the dagger. */
    public static void onUse() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.getConnection() == null)
            return;

        long now = now();
        long pressed = now - buttonAt <= EDGE_KEEP_MS ? buttonAt : now;
        roll(mc, now);
        if (running) {
            press(mc, now, pressed);
        } else if (now >= busyUntil) {
            running = true;
            confirmed = false;
            cut = false;
            start = firstStart = now;
            BloodMagicPacketHandler.INSTANCE.sendToServer(SacrificePressPacketProcessor.start());
        }
    }

    private static void press(Minecraft mc, long now, long pressed) {
        float mark = getMark();
        // no mark to aim at yet
        if (cut || mark < 0F)
            return;

        int at = (int) Math.max(0L, pressed - start);
        cut = true;
        cutAt = Math.min(1F, at / (float) lineMs);
        show(mc, CutResult.judge(cutAt, mark, goldWidth, goodWidth), line, now);
        BloodMagicPacketHandler.INSTANCE.sendToServer(SacrificePressPacketProcessor.press(line, Math.min(Short.MAX_VALUE, at)));
    }

    // Messages from the server

    public static void onLine(SacrificeLinePacketProcessor message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null)
            return;

        long now = now();
        switch (message.kind) {
            case SacrificeLinePacketProcessor.STARTED: {
                lineMs = message.lineMs;
                goldWidth = message.goldWidth;
                goodWidth = message.goodWidth;
                cutHealth = message.cutHealth;
                line = message.line;
                confirmed = true;
                lastResultLine = 0;
                setMark(line, message.markA);
                setMark(line + 1, message.markB);
                break;
            }
            case SacrificeLinePacketProcessor.CUT: {
                setMark(message.line + 1, message.markA);
                setMark(message.line + 2, message.markB);
                if (lastResultLine != message.line || lastResult != message.result)
                    show(mc, message.result, message.line, now);
                if (message.line == line && message.result == CutResult.HELD && !cut) {
                    cut = true;
                    cutAt = 1F;
                }
                lastFilled = message.filled;
                filledKnown = true;
                break;
            }
            default: {
                // an end that belongs to the sacrifice before this one is ignored
                if (running && (confirmed ? message.line >= line - 1 : message.line == SacrificeLinePacketProcessor.REFUSED))
                    end(now);
                break;
            }
        }
    }

    private static void setMark(int forLine, float mark) {
        int slot = forLine & MARKS - 1;
        MARK[slot] = mark;
        MARK_LINE[slot] = forLine;
    }

    // Frame and tick

    /** Reads the use button every frame: the game itself only looks 20 times a second, too coarse to time. */
    @SubscribeEvent
    public static void onFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START)
            return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            running = false;
            busyUntil = 0L;
            lastResult = null;
            return;
        }
        boolean down = isButtonDown(mc.gameSettings.keyBindUseItem.getKeyCode());
        if (down && !buttonDown)
            buttonAt = now();
        buttonDown = down;
        if (running)
            roll(mc, now());
    }

    private static boolean isButtonDown(int key) {
        if (key == 0)
            return false;
        if (key < 0)
            return Mouse.isCreated() && key + 100 >= 0 && key + 100 < Mouse.getButtonCount() && Mouse.isButtonDown(key + 100);
        return Keyboard.isCreated() && key < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(key);
    }

    /** Moves on to the next line, or ends, the same way the server does. */
    private static void roll(Minecraft mc, long now) {
        if (!running)
            return;
        if (!holdsDagger(mc.player) || !mc.player.isEntityAlive() || PlayerSacrificeHelper.hasSoulFray(mc.player) || !confirmed && now - firstStart > START_WAIT_MS) {
            end(now);
            return;
        }
        if (now - start < lineMs || !confirmed)
            return;
        if (!cut && !mc.player.isHandActive()) {
            end(now);
            return;
        }
        line++;
        start += lineMs;
        if (now - start > lineMs)
            start = now;
        cut = false;
    }

    private static void end(long now) {
        running = false;
        confirmed = false;
        endedAt = now;
        busyUntil = Math.max(busyUntil, start + lineMs);
    }

    private static boolean holdsDagger(EntityPlayer player) {
        return isTimed(player, player.getHeldItemMainhand()) || isTimed(player, player.getHeldItemOffhand());
    }

    private static boolean isTimed(EntityPlayer player, ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemSacrificialDagger && ((ItemSacrificialDagger) stack.getItem()).isTimed(stack, player);
    }

    // The result

    private static void show(Minecraft mc, CutResult result, int forLine, long now) {
        lastResult = result;
        lastResultLine = forLine;
        lastResultAt = now;
        filledKnown = false;

        boolean effects = ConfigHandler.client.sacrificeLineEffects;
        EntityPlayer player = mc.player;
        int drops = CUT_PARTICLES + (effects && result == CutResult.GOLD ? GOLD_PARTICLES : 0);
        for (int i = 0; i < drops; i++)
            player.world.spawnParticle(EnumParticleTypes.REDSTONE, player.posX + Math.random() - Math.random(), player.posY + Math.random() - Math.random(), player.posZ + Math.random() - Math.random(), 0, 0, 0);
        if (!effects)
            return;
        if (result == CutResult.GOLD)
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F));
        else if (result == CutResult.GOOD)
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.BLOCK_NOTE_HAT, 1.2F));
        else if (result == CutResult.MISS)
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.BLOCK_NOTE_BASS, 0.6F));
    }
}
