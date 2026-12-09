package cubicdreams.fairycompanion.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import cubicdreams.fairycompanion.FairyCompanion;
import cubicdreams.fairycompanion.net.HighlightPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;

import java.util.ArrayList;
import java.util.List;

/** Draws the fairy's highlights: glowing boxes seen through walls (treasure) and soft squares on the floor (dark spots). */
@EventBusSubscriber(modid = FairyCompanion.MODID, value = Dist.CLIENT)
public final class ClientHighlights {
    private record Mark(BlockPos pos, int color, long until, int ticks) {}

    private static final List<Mark> OUTLINES = new ArrayList<>();
    private static final List<Mark> FLOORS = new ArrayList<>();
    private record EntityMark(int id, int color, long until, int ticks) {}
    private static final List<EntityMark> ENTITIES = new ArrayList<>();

    private ClientHighlights() {}

    private static int view(int rgb) { return cubicdreams.fairycompanion.entity.FairyEntity.ALERT_VIEW.applyAsInt(rgb); }

    public static void accept(HighlightPayload p) {
        long now = now();
        if (p.style() == HighlightPayload.ENTITIES) {
            for (int id : p.entities()) {
                ENTITIES.removeIf(m -> m.id == id);
                ENTITIES.add(new EntityMark(id, view(p.color()), now + p.ticks(), p.ticks()));
                cubicdreams.fairycompanion.GlowMarks.set(id, view(p.color())); // monsters glow like with a Spectral arrow (see the mixins)
            }
            return;
        }
        if (p.style() == HighlightPayload.FLOOR) FLOORS.clear();
        List<Mark> into = p.style() == HighlightPayload.FLOOR ? FLOORS : OUTLINES;
        for (BlockPos b : p.blocks()) {
            into.removeIf(m -> m.pos.equals(b));
            into.add(new Mark(b, view(p.color()), now + p.ticks(), p.ticks()));
        }
    }

    /** For tests and debugging. */
    public static int count() { return OUTLINES.size() + FLOORS.size() + ENTITIES.size(); }

    private static long now() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { OUTLINES.clear(); FLOORS.clear(); ENTITIES.clear(); cubicdreams.fairycompanion.GlowMarks.clear(); }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        long now = now();
        OUTLINES.removeIf(m -> m.until <= now);
        FLOORS.removeIf(m -> m.until <= now);
        var level = Minecraft.getInstance().level;
        ENTITIES.removeIf(m -> {
            boolean gone = m.until <= now || level == null || !(level.getEntity(m.id) instanceof net.minecraft.world.entity.LivingEntity le) || !le.isAlive();
            if (gone && ENTITIES.stream().filter(o -> o.id == m.id).count() <= 1) cubicdreams.fairycompanion.GlowMarks.remove(m.id);
            return gone;
        });
        if (OUTLINES.isEmpty() && FLOORS.isEmpty()) return;

        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest(); // seen through walls
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_ALWAYS);

        BufferBuilder quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Mark m : OUTLINES) box(quads, m, cam, now, pt, 0.18F, true);
        for (Mark m : FLOORS) floor(quads, m, cam, now, pt, 0.35F);
        draw(quads.build());

        RenderSystem.lineWidth(2.0F);
        BufferBuilder lines = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (Mark m : OUTLINES) box(lines, m, cam, now, pt, 0.9F, false);
        for (Mark m : FLOORS) floorEdges(lines, m, cam, now, pt, 0.8F);
        draw(lines.build());
        RenderSystem.lineWidth(1.0F);

        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void draw(MeshData mesh) {
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** Fades in over the first half second and out over the last two seconds, with a gentle pulse. */
    private static int alpha(Mark m, long now, float pt, float max) {
        float left = m.until - now - pt;
        float age = m.ticks - left;
        float a = Math.min(1F, Math.min(age / 10F, left / 40F));
        float pulse = 0.85F + 0.15F * (float) Math.sin((now + pt) * 0.25);
        return Math.max(0, Math.min(255, (int) (a * pulse * max * 255)));
    }

    private static void v(BufferBuilder b, double x, double y, double z, int c, int a) {
        b.addVertex((float) x, (float) y, (float) z).setColor((c >> 16) & 255, (c >> 8) & 255, c & 255, a);
    }

    private static void box(BufferBuilder b, Mark m, Vec3 cam, long now, float pt, float max, boolean faces) {
        int a = alpha(m, now, pt, max);
        if (a <= 0) return;
        double e = 0.002, x0 = m.pos.getX() - cam.x - e, y0 = m.pos.getY() - cam.y - e, z0 = m.pos.getZ() - cam.z - e;
        double x1 = x0 + 1 + 2 * e, y1 = y0 + 1 + 2 * e, z1 = z0 + 1 + 2 * e;
        int c = m.color;
        if (faces) {
            v(b, x0, y0, z0, c, a); v(b, x1, y0, z0, c, a); v(b, x1, y0, z1, c, a); v(b, x0, y0, z1, c, a);
            v(b, x0, y1, z0, c, a); v(b, x0, y1, z1, c, a); v(b, x1, y1, z1, c, a); v(b, x1, y1, z0, c, a);
            v(b, x0, y0, z0, c, a); v(b, x0, y1, z0, c, a); v(b, x1, y1, z0, c, a); v(b, x1, y0, z0, c, a);
            v(b, x0, y0, z1, c, a); v(b, x1, y0, z1, c, a); v(b, x1, y1, z1, c, a); v(b, x0, y1, z1, c, a);
            v(b, x0, y0, z0, c, a); v(b, x0, y0, z1, c, a); v(b, x0, y1, z1, c, a); v(b, x0, y1, z0, c, a);
            v(b, x1, y0, z0, c, a); v(b, x1, y1, z0, c, a); v(b, x1, y1, z1, c, a); v(b, x1, y0, z1, c, a);
        } else {
            double[][] p = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
            int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
            for (int[] ed : edges) {
                v(b, p[ed[0]][0], p[ed[0]][1], p[ed[0]][2], c, a);
                v(b, p[ed[1]][0], p[ed[1]][1], p[ed[1]][2], c, a);
            }
        }
    }

    private static void boxLines(BufferBuilder b, double x0, double y0, double z0, double x1, double y1, double z1, int c, int a) {
        if (a <= 0) return;
        double[][] p = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] ed : edges) {
            v(b, p[ed[0]][0], p[ed[0]][1], p[ed[0]][2], c, a);
            v(b, p[ed[1]][0], p[ed[1]][1], p[ed[1]][2], c, a);
        }
    }

    private static void floor(BufferBuilder b, Mark m, Vec3 cam, long now, float pt, float max) {
        int a = alpha(m, now, pt, max);
        if (a <= 0) return;
        double x0 = m.pos.getX() - cam.x + 0.15, z0 = m.pos.getZ() - cam.z + 0.15, y = m.pos.getY() - cam.y + 0.02;
        v(b, x0, y, z0, m.color, a); v(b, x0, y, z0 + 0.7, m.color, a); v(b, x0 + 0.7, y, z0 + 0.7, m.color, a); v(b, x0 + 0.7, y, z0, m.color, a);
    }

    private static void floorEdges(BufferBuilder b, Mark m, Vec3 cam, long now, float pt, float max) {
        int a = alpha(m, now, pt, max);
        if (a <= 0) return;
        double x0 = m.pos.getX() - cam.x + 0.15, z0 = m.pos.getZ() - cam.z + 0.15, y = m.pos.getY() - cam.y + 0.02, s = 0.7;
        double[][] p = {{x0, z0}, {x0 + s, z0}, {x0 + s, z0 + s}, {x0, z0 + s}};
        for (int i = 0; i < 4; i++) {
            double[] p0 = p[i], p1 = p[(i + 1) % 4];
            v(b, p0[0], y, p0[1], m.color, a);
            v(b, p1[0], y, p1[1], m.color, a);
        }
    }
}
