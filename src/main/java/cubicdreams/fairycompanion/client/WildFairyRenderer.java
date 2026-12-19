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
        if (fairy.isInvisible()) return; // inside a fairy house for a while (0.24.0)
        float t = fairy.tickCount + partialTick;
        float pulse = Mth.sin(t * 0.25F + fairy.getId());
        int c = fairy.getColor();
        pose.pushPose();
        pose.translate(0, fairy.getBbHeight() / 2F, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        FairyRenderer.drawFairy(pose, buffers, ((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F, 0.8F + 0.04F * pulse, 1F, t * 1.7F);
        pose.popPose();
        if (fairy.isSwarming() && !cubicdreams.fairycompanion.entity.FairyEntity.FEWER_PARTICLES) {
            double d=entityRenderDispatcher.distanceToSqr(fairy);
            int copies=d<2.25 || d>40*40 ? 0 : d<18*18 ? 16 : 4;
            var particles=net.minecraft.client.Minecraft.getInstance().options.particles().get();
            copies=switch(particles) { case MINIMAL -> 0; case DECREASED -> copies/4; default -> copies; };
            // Staggered spirals sweep out from each of the real spirits, then follow their dives.
            for (int i=0;i<copies;i++) {
                float seed=i*2.39996F+fairy.getId()*1.37F;
                float a=seed+t*(.075F+.017F*(i%4));
                float radius=(.42F+.055F*i)*Math.min(1F,t/12F);
                pose.pushPose();
                pose.translate(radius*Mth.cos(a),.28F+.48F*Mth.sin(seed+t*.15F),radius*Mth.sin(a));
                pose.mulPose(entityRenderDispatcher.cameraOrientation());
                FairyRenderer.drawSprite(pose,buffers,((c>>16)&255)/255F,((c>>8)&255)/255F,(c&255)/255F,
                        .28F+.05F*(i%4),.8F+.1F*Mth.sin(a),t*1.6F+seed);
                pose.popPose();
            }
        }
        var wish = fairy.getWish();
        if (!wish.isEmpty()) { // the thought bubble: the flower it wishes for, bobbing above it, with a few little dots below
            pose.pushPose();
            pose.translate(0, fairy.getBbHeight() + 0.55 + 0.05 * Mth.sin(t * 0.12F), 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180)); // face the camera, not away from it (a dark back side)
            pose.scale(0.45F, 0.45F, 0.45F);
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(wish, net.minecraft.world.item.ItemDisplayContext.FIXED,
                    net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    pose, buffers, fairy.level(), fairy.getId());
            pose.popPose();
        }
        super.render(fairy, yaw, partialTick, pose, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(WildFairyEntity fairy) { return FairyRenderer.TEXTURE; }
}
