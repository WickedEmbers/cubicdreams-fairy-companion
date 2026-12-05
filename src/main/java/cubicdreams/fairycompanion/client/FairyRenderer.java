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

/** Draws the fairy as two camera-facing glowing sprites (a tinted halo and a bright core), always at full brightness. */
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
        float t = fairy.tickCount + partialTick;
        FairyEntity.Mood mood = fairy.getMood();
        float speed = switch (mood) { case SLEEPY -> 0.06F; case JITTERY -> 0.5F; case HAPPY, DANCING -> 0.3F; default -> 0.15F; };
        float glow = mood == FairyEntity.Mood.SLEEPY ? 0.55F : 1.0F;
        float pulse = Mth.sin(t * speed + fairy.getId());
        float flicker = mood == FairyEntity.Mood.JITTERY ? (Mth.sin(t * 2.3F) * 0.05F) : 0F;

        int c = fairy.getColor();
        float r = ((c >> 16) & 255) / 255F, g = ((c >> 8) & 255) / 255F, b = (c & 255) / 255F;

        pose.pushPose();
        pose.translate(0, fairy.getBbHeight() / 2F, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float halo = (1.1F + 0.12F * pulse + flicker) * (mood == FairyEntity.Mood.SLEEPY ? 0.85F : 1F);
        drawGlow(pose, buffers, r, g, b, halo, glow);
        pose.popPose();

        net.minecraft.world.item.ItemStack carried = fairy.getCarried();
        if (!carried.isEmpty()) { // dangles just below the glow, slowly turning
            pose.pushPose();
            pose.translate(0, -0.12F + 0.03F * pulse, 0);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(t * 4F));
            pose.scale(0.45F, 0.45F, 0.45F);
            items.renderStatic(carried, net.minecraft.world.item.ItemDisplayContext.GROUND, FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffers, fairy.level(), fairy.getId());
            pose.popPose();
        }

        super.render(fairy, yaw, partialTick, pose, buffers, packedLight); // name tag
    }

    /** A tinted halo, a lighter core and a white-hot centre, already facing the camera. Shared with wild fairies. */
    static void drawGlow(PoseStack pose, MultiBufferSource buffers, float r, float g, float b, float halo, float glow) {
        VertexConsumer vc = buffers.getBuffer(RenderType.eyes(TEXTURE));
        quad(vc, pose, halo, r * glow, g * glow, b * glow);
        float core = halo * 0.33F;
        quad(vc, pose, core, Mth.lerp(0.7F, r, 1F) * glow, Mth.lerp(0.7F, g, 1F) * glow, Mth.lerp(0.7F, b, 1F) * glow);
        quad(vc, pose, core * 0.6F, glow, glow, glow); // white-hot centre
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
