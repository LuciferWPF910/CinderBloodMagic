package WayofTime.bloodmagic.client.hud.element;

import WayofTime.bloodmagic.BloodMagic;
import WayofTime.bloodmagic.ConfigHandler;
import WayofTime.bloodmagic.client.SacrificeLineClient;
import WayofTime.bloodmagic.client.hud.ElementRegistry;
import WayofTime.bloodmagic.client.hud.GuiEditHUD;
import WayofTime.bloodmagic.sacrifice.CutResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.vecmath.Vector2f;

/**
 * The line of the Sacrificial Dagger's timed cut: blood runs along it, over the mark. Two draw calls at most.
 * Sits under the crosshair until it is moved in the HUD editor.
 */
@SideOnly(Side.CLIENT)
public class ElementSacrificeLine extends HUDElement {

    public static final ResourceLocation KEY = new ResourceLocation(BloodMagic.MODID, "sacrifice_line");
    public static final Vector2f DEFAULT_POSITION = new Vector2f(0.35F, 0.55F);

    /*
     * WIDTH / HEIGHT   size of the element
     * LINE_Y           the line's place in it
     * UNDER_CROSSHAIR  distance from the middle of the screen, at the default place
     * FADE_MS          the line leaving
     * RESULT_MS        how long a result shows
     * FLASH_MS         how long the mark stays lit after a cut
     */
    private static final int WIDTH = 144;
    private static final int HEIGHT = 34;
    private static final int LINE_Y = 17;
    private static final int UNDER_CROSSHAIR = 8;
    private static final float FADE_MS = 220F;
    private static final float RESULT_MS = 900F;
    private static final float FLASH_MS = 260F;

    private static final int OUTLINE = 0x1A0708, TRACK = 0x35100F, TRACK_LOW = 0x5C1A18;
    private static final int BLOOD = 0xB01622, BLOOD_HIGH = 0xE2414A;
    private static final int MARK = 0xC9523C, MARK_HIGH = 0xF08A62, MARK_LOW = 0x7E2A20;
    private static final int GOLD = 0xF0B63C, GOLD_HIGH = 0xFFF2BE, GOLD_LOW = 0xB9771C;
    private static final int BONE = 0xF4E9DA, SPENT = 0x8C7B76, WHITE = 0xFFFFFF;

    public ElementSacrificeLine() {
        super(WIDTH, HEIGHT);
    }

    @Override
    public boolean shouldRender(Minecraft minecraft) {
        if (minecraft.player == null)
            return false;

        long now = SacrificeLineClient.now();
        return SacrificeLineClient.isRunning() || SacrificeLineClient.getEndedAge(now) < FADE_MS
                || SacrificeLineClient.getLastResult() != null && SacrificeLineClient.getLastResultAge(now) < RESULT_MS;
    }

    @Override
    public void draw(ScaledResolution resolution, float partialTicks, int drawX, int drawY) {
        Minecraft mc = Minecraft.getMinecraft();
        boolean sample = mc.currentScreen instanceof GuiEditHUD;
        if (!sample && DEFAULT_POSITION.equals(ElementRegistry.getPosition(KEY))) {
            drawX = (resolution.getScaledWidth() - WIDTH) / 2;
            drawY = resolution.getScaledHeight() / 2 + UNDER_CROSSHAIR;
        }

        long now = SacrificeLineClient.now();
        if (sample)
            drawLine(drawX, drawY, 0.4F, 0.66F, -1F, null, 1F, 1F, false, now);
        else if (SacrificeLineClient.isRunning() || SacrificeLineClient.getEndedAge(now) < FADE_MS) {
            float alpha = SacrificeLineClient.isRunning() ? 1F : 1F - SacrificeLineClient.getEndedAge(now) / FADE_MS;
            boolean cut = SacrificeLineClient.isCut();
            float flash = cut ? Math.max(0F, 1F - SacrificeLineClient.getLastResultAge(now) / FLASH_MS) : 0F;
            drawLine(drawX, drawY, SacrificeLineClient.getPosition(now), SacrificeLineClient.getMark(), cut ? SacrificeLineClient.getCutPosition() : -1F,
                    SacrificeLineClient.getLastResult(), alpha, flash, SacrificeLineClient.isNextCutDeadly(mc.player), now);
        }
        if (!sample)
            drawText(mc, drawX, drawY, now);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /** mark and cutAt: below 0 = none. */
    private static void drawLine(int drawX, int drawY, float position, float mark, float cutAt, CutResult result, float alpha, float flash, boolean deadly, long now) {
        boolean effects = ConfigHandler.client.sacrificeLineEffects;
        float left = 4F, width = WIDTH - 8F;
        float head = left + width * position;
        boolean cut = cutAt >= 0F;

        GlStateManager.pushMatrix();
        GlStateManager.translate(drawX, drawY + LINE_Y, 0F);
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        try {
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

            int rim = deadly ? mix(OUTLINE, 0xFF2A2A, 0.5F + 0.5F * (float) Math.sin(now / 90D)) : OUTLINE;
            rect(buffer, left - 2, -3, width + 4, 7, rim, alpha);
            rect(buffer, left - 3, -2, width + 6, 5, rim, alpha);
            rect(buffer, left - 1, -2, width + 2, 4, TRACK, alpha);
            rect(buffer, left - 1, 2, width + 2, 1, TRACK_LOW, alpha);

            // the blood behind the head
            float blood = alpha * (cut ? 0.55F : 1F);
            fade(buffer, left - 1, -2, head - left + 1, 4, TRACK_LOW, BLOOD, blood);
            fade(buffer, left - 1, -2, head - left + 1, 1, MARK_LOW, BLOOD_HIGH, blood);

            if (mark >= 0F) {
                float middle = left + width * mark;
                float good = Math.max(4F, width * SacrificeLineClient.getGoodWidth());
                float gold = Math.max(2F, width * SacrificeLineClient.getGoldWidth());
                boolean hitGold = cut && result == CutResult.GOLD;
                boolean hitGood = cut && result == CutResult.GOOD;
                float lit = cut && !hitGold && !hitGood ? alpha * 0.45F : alpha;
                if (effects)
                    glow(buffer, middle, good * 0.5F + 6F + (hitGold ? 18F * flash : 0F), 10F + (hitGold ? 8F * flash : 0F), GOLD, (cut ? hitGold ? 0.75F * flash : 0F : 0.22F) * alpha);
                block(buffer, middle - good / 2F, good, 4, mix(MARK, WHITE, hitGood ? flash : 0F), MARK_HIGH, MARK_LOW, lit);
                block(buffer, middle - gold / 2F, gold, 5, mix(GOLD, WHITE, hitGold ? flash : 0F), GOLD_HIGH, GOLD_LOW, lit);
            }

            if (cut)
                head(buffer, left + width * cutAt, 6, result == CutResult.GOLD ? GOLD_HIGH : result == CutResult.MISS ? SPENT : BONE, alpha);
            head(buffer, head, cut ? 3 : 7, cut ? SPENT : BONE, alpha * (cut ? 0.6F : 1F));
            Tessellator.getInstance().draw();
        } finally {
            GlStateManager.shadeModel(GL11.GL_FLAT);
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
    }

    private static void drawText(Minecraft mc, int drawX, int drawY, long now) {
        CutResult result = SacrificeLineClient.getLastResult();
        float age = SacrificeLineClient.getLastResultAge(now) / RESULT_MS;
        if (result != null && age < 1F && SacrificeLineClient.isFilledKnown()) {
            int filled = SacrificeLineClient.getLastFilled();
            String text = filled > 0 ? I18n.format("hud.bloodmagic.sacrifice.lp", filled) : I18n.format(filled < 0 ? "hud.bloodmagic.sacrifice.none" : "hud.bloodmagic.sacrifice.full");
            int color = filled <= 0 ? SPENT : result == CutResult.GOLD ? 0xFFD24A : result == CutResult.MISS ? 0xB08C86 : 0xFF8F84;
            centred(mc.fontRenderer, text, drawX, drawY + 1 - Math.round(3F * age), color, Math.min(1F, 2.5F * (1F - age)));
        }
        if (SacrificeLineClient.isRunning() && !SacrificeLineClient.isCut() && SacrificeLineClient.isNextCutDeadly(mc.player))
            centred(mc.fontRenderer, I18n.format("hud.bloodmagic.sacrifice.deadly"), drawX, drawY + LINE_Y + 9, 0xFF5050, 1F);
    }

    private static void centred(FontRenderer font, String text, int drawX, int y, int color, float alpha) {
        int a = Math.round(alpha * 255F);
        // the font renderer draws an alpha below 4 as solid
        if (a < 4)
            return;
        GlStateManager.enableBlend();
        font.drawStringWithShadow(text, drawX + (WIDTH - font.getStringWidth(text)) / 2F, y, a << 24 | color);
    }

    // Shapes

    /** A raised block on the line, lit from above. */
    private static void block(BufferBuilder buffer, float x, float width, float reach, int color, int high, int low, float alpha) {
        rect(buffer, x - 1, -reach, width + 2, reach * 2 + 1, OUTLINE, alpha);
        rect(buffer, x, -reach + 1, width, reach * 2 - 1, color, alpha);
        rect(buffer, x, -reach + 1, width, 1, high, alpha);
        rect(buffer, x, reach - 1, width, 1, low, alpha);
    }

    /** The moving edge: a thin blade with a point at both ends. */
    private static void head(BufferBuilder buffer, float x, int reach, int color, float alpha) {
        rect(buffer, x - 1.5F, -reach, 3, reach * 2 + 1, OUTLINE, alpha * 0.8F);
        rect(buffer, x - 0.5F, -reach, 1, reach * 2 + 1, color, alpha);
        rect(buffer, x - 1.5F, -1, 3, 3, color, alpha);
    }

    private static void glow(BufferBuilder buffer, float x, float reachX, float reachY, int color, float alpha) {
        if (alpha <= 0.01F)
            return;
        for (int side = -1; side <= 1; side += 2) {
            for (int up = -1; up <= 1; up += 2) {
                float ex = x + side * reachX, ey = up * reachY;
                boolean flip = side * up < 0;
                vertex(buffer, x, 0, color, alpha);
                vertex(buffer, flip ? x : ex, flip ? ey : 0, color, 0F);
                vertex(buffer, ex, ey, color, 0F);
                vertex(buffer, flip ? ex : x, flip ? 0 : ey, color, 0F);
            }
        }
    }

    private static void rect(BufferBuilder buffer, float x, float y, float width, float height, int color, float alpha) {
        fade(buffer, x, y, width, height, color, color, alpha);
    }

    /** Runs from one colour on the left to another on the right. */
    private static void fade(BufferBuilder buffer, float x, float y, float width, float height, int from, int to, float alpha) {
        if (width <= 0F)
            return;
        vertex(buffer, x, y + height, from, alpha);
        vertex(buffer, x + width, y + height, to, alpha);
        vertex(buffer, x + width, y, to, alpha);
        vertex(buffer, x, y, from, alpha);
    }

    private static void vertex(BufferBuilder buffer, float x, float y, int color, float alpha) {
        buffer.pos(x, y, 0D).color((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, Math.max(0F, Math.min(1F, alpha))).endVertex();
    }

    private static int mix(int from, int to, float share) {
        int r = Math.round((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * share);
        int g = Math.round((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * share);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * share);
        return r << 16 | g << 8 | b;
    }
}
