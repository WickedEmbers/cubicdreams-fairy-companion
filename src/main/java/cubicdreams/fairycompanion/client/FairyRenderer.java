package cubicdreams.fairycompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.entity.FairyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the fairy as camera-facing sprites (glow, wings, fuzzy body), always at full brightness. */
public class FairyRenderer extends EntityRenderer<FairyEntity> {
    static final ResourceLocation TEXTURE = FairyCompanion.id("textures/entity/fairy_glow.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    private final net.minecraft.client.renderer.entity.ItemRenderer items;

    public FairyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
        this.shadowRadius = 0F;
    }

    @Override
    public void render(FairyEntity fairy, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        if (fairy.isInvisible()) return; // inside the fairy house for a nap or a visit
        float t = fairy.tickCount + partialTick;
        FairyEntity.Mood mood = fairy.getMood();
        float speed = switch (mood) { case SLEEPY, SAD -> 0.06F; case JITTERY -> 0.5F; case HAPPY, DANCING -> 0.3F; default -> 0.15F; };
        float pulse = Mth.sin(t * speed + fairy.getId());
        // dimmer when sad, sleepy or low on sparkle
        float glow = (mood == FairyEntity.Mood.SLEEPY || mood == FairyEntity.Mood.SAD ? 0.7F : 1.0F) * (0.6F + 0.4F * Mth.clamp(fairy.getSparkle() * 2F, 0F, 1F));
        float focusScale = 1F;
        if (fairy.isFocused()) { // 0.31.0 (T5): Focus: a slow, deep pulse (about 4 seconds a beat)
            float beat = 0.5F + 0.5F * Mth.sin(t * 0.08F);
            glow *= 0.55F + 0.6F * beat;
            focusScale = 0.95F + 0.12F * beat;
            pulse = 0F;
        }
        float flap = fairy.isPerched() ? t * 0.35F : mood == FairyEntity.Mood.SLEEPY || mood == FairyEntity.Mood.SAD ? t * 0.9F : t * 1.7F;
        float droop = mood == FairyEntity.Mood.SAD ? -0.05F : 0F;

        int c = fairy.getDisplayColor(partialTick);
        float r = ((c >> 16) & 255) / 255F, g = ((c >> 8) & 255) / 255F, b = (c & 255) / 255F;

        pose.pushPose();
        pose.translate(0, fairy.getBbHeight() / 2F + droop, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        drawFairy(pose, buffers, r, g, b, (1F + 0.04F * pulse) * focusScale, glow, flap);
        pose.popPose();

        net.minecraft.world.item.ItemStack carried = fairy.displayedItem();
        if (!carried.isEmpty()) { // dangles just below it, slowly turning
            pose.pushPose();
            pose.translate(0, -0.12F + 0.03F * pulse, 0);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(t * 4F));
            pose.scale(0.45F, 0.45F, 0.45F);
            items.renderStatic(carried, net.minecraft.world.item.ItemDisplayContext.GROUND, FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffers, fairy.level(), fairy.getId());
            pose.popPose();
        }

        super.render(fairy, yaw, partialTick, pose, buffers, packedLight); // name tag
        var say = ClientChatter.lines(fairy.getId());
        if (!say.isEmpty()) { // chatter: a few short lines above her, the last one lowest
            pose.pushPose();
            pose.translate(0, 0.3F, 0);
            for (int i = say.size() - 1; i >= 0; i--) {
                renderNameTag(fairy, say.get(i), pose, buffers, packedLight, partialTick);
                pose.translate(0, 0.25F, 0);
            }
            pose.popPose();
        }
    }

    /** 1.0.3: the fairy drawn flat in a screen (the colour preview on the Fairy tab), {@code size} pixels a block, at full glow. */
    public static void drawPreview(net.minecraft.client.gui.GuiGraphics g, int x, int y, float size, int color, float t) {
        float r = ((color >> 16) & 255) / 255F, gr = ((color >> 8) & 255) / 255F, b = (color & 255) / 255F;
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 100);
        pose.scale(size, -size, size);
        drawFairy(pose, g.bufferSource(), r, gr, b, 1F + 0.04F * Mth.sin(t * 0.15F), 1F, t * 1.7F);
        g.flush();
        pose.popPose();
    }

    static final ResourceLocation SHEET = FairyCompanion.id("textures/entity/fairy.png");

    /**
     * The fairy, already facing the camera: a soft glow behind, two tiny flapping wings and a fuzzy body in its colour with a
     * lighter middle. Body and wings share one texture, so they are drawn together, wings first. Shared with wild fairies.
 */
    /** How far her middle is lightened toward white (0 = her own colour). 0.36.0: 0.3, was 0.6. Public only so dev screenshots can compare. */
    public static float centreLift = 0.3F;

    static void drawFairy(PoseStack pose, MultiBufferSource buffers, float r, float g, float b, float scale, float glow, float flap) {
        // a faint halo for the glow (additive)
        VertexConsumer halo = buffers.getBuffer(RenderType.eyes(TEXTURE));
        // a very dark fairy (0.24.0: black) gets a faint pale-violet halo instead, so she can still be seen at night
        float lum = 0.3F * r + 0.59F * g + 0.11F * b, hr = r, hg = g, hb = b;
        if (lum < 0.25F) { hr = Math.max(r, 0.5F); hg = Math.max(g, 0.42F); hb = Math.max(b, 0.62F); }
        quad(halo, pose, 0.75F * scale, hr * glow * 0.55F, hg * glow * 0.55F, hb * glow * 0.55F);


        drawSprite(pose,buffers,r,g,b,scale,glow,flap);
    }

    // A nearby swarm shares the same sprite batch. Extra silhouettes skip the additive halo pass.
    static void drawSprite(PoseStack pose, MultiBufferSource buffers, float r, float g, float b, float scale, float glow, float flap) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(SHEET));
        PoseStack.Pose p = pose.last();
        // wings: each opens and closes (narrows) with the flap; root at the body's side, slightly above the middle
        float open = 0.35F + 0.65F * Math.abs(Mth.cos(flap));
        float ww = 0.2F * scale * open, wh = 0.2F * scale, wy = 0.02F * scale;
        float wr = Mth.lerp(0.75F, r, 1F), wg = Mth.lerp(0.75F, g, 1F), wb = Mth.lerp(0.75F, b, 1F);
        float root = 0.05F * scale;
        rect(vc, p, root, wy - wh / 2, root + ww, wy + wh / 2, 0.5F, 1F, 0F, 1F, wr, wg, wb, 0.9F);       // right
        rect(vc, p, -root - ww, wy - wh / 2, -root, wy + wh / 2, 1F, 0.5F, 0F, 1F, wr, wg, wb, 0.9F);     // left (mirrored)
        // the fuzzy body, then a lighter middle
        float h = 0.17F * scale;
        rect(vc, p, -h, -h, h, h, 0F, 0.5F, 0F, 1F, r * glow + 0.08F, g * glow + 0.08F, b * glow + 0.08F, 1F);
        float m = h * 0.45F;
        float lift = centreLift;
        rect(vc, p, -m, -m, m, m, 0F, 0.5F, 0F, 1F, Mth.lerp(lift, r, 1F) * glow, Mth.lerp(lift, g, 1F) * glow, Mth.lerp(lift, b, 1F) * glow, 0.85F);
    }

    /** A rectangle in the camera plane with a part of the sheet (u0..u1, v0..v1). */
    private static void rect(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float x1, float y1,
                             float u0, float u1, float v0, float v1, float r, float g, float b, float a) {
        r = Math.min(r, 1F); g = Math.min(g, 1F); b = Math.min(b, 1F);
        vc.addVertex(p, x0, y0, 0).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x1, y0, 0).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x1, y1, 0).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x0, y1, 0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
    }

    private static void quad(VertexConsumer vc, PoseStack pose, float size, float r, float g, float b) {
        PoseStack.Pose p = pose.last();
        float h = size / 2F;
        vertex(vc, p, -h, -h, r, g, b, 0, 1);
        vertex(vc, p, h, -h, r, g, b, 1, 1);
        vertex(vc, p, h, h, r, g, b, 1, 0);
        vertex(vc, p, -h, h, r, g, b, 0, 0);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float r, float g, float b, float u, float v) {
        vc.addVertex(p, x, y, 0).setColor(r, g, b, 1F).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(p, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(FairyEntity fairy) {
        return TEXTURE;
    }
}
