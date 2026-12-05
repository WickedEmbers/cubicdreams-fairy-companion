package cubicdreams.fairycompanion.client;

import com.mojang.blaze3d.vertex.PoseStack;
import cubicdreams.fairycompanion.entity.WildFairyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Same glow as the companion, a bit smaller and with a quicker flicker. */
public class WildFairyRenderer extends EntityRenderer<WildFairyEntity> {
    public WildFairyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0F;
    }

    @Override
    public void render(WildFairyEntity fairy, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        float t = fairy.tickCount + partialTick;
        float pulse = Mth.sin(t * 0.25F + fairy.getId());
        int c = fairy.getColor();
        pose.pushPose();
        pose.translate(0, fairy.getBbHeight() / 2F, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        FairyRenderer.drawFairy(pose, buffers, ((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F, 0.8F + 0.04F * pulse, 1F, t * 1.7F);
        pose.popPose();
        super.render(fairy, yaw, partialTick, pose, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(WildFairyEntity fairy) { return FairyRenderer.TEXTURE; }
}
