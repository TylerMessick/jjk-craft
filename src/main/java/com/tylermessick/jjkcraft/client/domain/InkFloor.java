package com.tylermessick.jjkcraft.client.domain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Chimera Shadow Garden's floor: ink-black liquid shadow laid over the real ground in range (an incomplete domain, in
 * place, no barrier). Each running garden is a "csg_floor" SpellFx at its centre (size = radius, style 1 while it
 * recedes) so everyone nearby sees it, caster or not. The surface is a mesh over the top of every column (and the
 * risers where the ground steps down, so it pours over steps), drawn with the ink_floor shader: rippling, glossy, a
 * violet sheen at its creeping edge; it spreads from the centre over 0.8 s and draws back over 0.6 s. The expansion
 * cinematic's "ink_spread" cue draws the same floor around the caster before the domain starts. Bodies standing on it
 * leave faint lilac reflections stretched toward the eye.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class InkFloor {
    private InkFloor() {}

    static final int SPREAD_T = 16, RECEDE_T = 12;

    private record Key(ClientLevel level, BlockPos origin, int radius) {}

    private static final class Mesh {
        VertexBuffer vb;
        long built;
        boolean empty;
    }

    private static final Map<Key, Mesh> MESHES = new HashMap<>();
    /** Cinematic cue: centre, radius and seconds since the cue, or radius 0 for none. */
    static Vec3 cueAt = Vec3.ZERO;
    static float cueRadius, cueSpread;

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || DomainShaders.inkFloor == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        boolean drew = false;
        float cueLeft = cueRadius > 0 ? cueSpread : 0;
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof SpellFx fx) || !"csg_floor".equals(fx.kind())) continue;
            float r = fx.size();
            float age = fx.tickCount + partial;
            float spread = r * ease(Math.min(1f, age / SPREAD_T));
            if (cueRadius > 0 && fx.position().distanceToSqr(cueAt) < 4) spread = Math.max(spread, Math.min(r, cueLeft));
            float alpha = 1;
            if (fx.style() == 1) {
                float k = Math.min(1f, (fx.tickCount - fx.len() + partial) / RECEDE_T);
                spread *= 1 - ease(k);
                alpha = 1 - k * 0.4f;
            }
            if (fx.position().distanceToSqr(cam) > (r + 96) * (r + 96)) continue;
            draw(e, mc.level, fx.position(), r, spread, alpha, cam, partial);
            reflections(e, mc, fx.position(), spread, cam, partial);
            drew = true;
        }
        if (!drew && Interiors.in(Interiors.INK)) {
            // the domain this client is in, with no floor shape near it (the debug preview sends only the state)
            float r = ClientDomainState.radius;
            float spread = r * ease(Math.min(1f, Interiors.age(partial) / SPREAD_T)) * Math.min(1f, Interiors.fade(partial) * 3f);
            draw(e, mc.level, ClientDomainState.center, r, spread, 1, cam, partial);
            reflections(e, mc, ClientDomainState.center, spread, cam, partial);
            drew = true;
        }
        if (!drew && cueRadius > 0) {
            draw(e, mc.level, cueAt, cueRadius, cueSpread, 1, cam, partial);
            reflections(e, mc, cueAt, cueSpread, cam, partial);
        }
        // forget meshes not drawn for a while
        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Key, Mesh>> it = MESHES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Mesh> m = it.next();
            if (m.getKey().level != mc.level || now - m.getValue().built > 400) {
                if (m.getValue().vb != null) m.getValue().vb.close();
                it.remove();
            }
        }
    }

    static float ease(float k) {
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    private static void draw(RenderLevelStageEvent e, ClientLevel level, Vec3 center, float radius, float spread, float alpha, Vec3 cam, float partial) {
        if (spread <= 0.05f) return;
        BlockPos origin = BlockPos.containing(center);
        Key key = new Key(level, origin, Math.round(radius));
        Mesh m = MESHES.computeIfAbsent(key, k -> new Mesh());
        long now = level.getGameTime();
        if (m.vb == null || now - m.built > 80) {
            if (m.vb != null) m.vb.close();
            m.vb = null;
            BufferBuilder b = build(level, origin, radius);
            com.mojang.blaze3d.vertex.MeshData data = b.build();
            m.empty = data == null;
            if (data != null) m.vb = DomainDraw.upload(data, VertexBuffer.Usage.STATIC);
            m.built = now;
        }
        if (m.empty || m.vb == null) return;
        var sh = DomainShaders.inkFloor;
        Vec3 o = Vec3.atBottomCenterOf(origin);
        Vec3 rel = new Vec3(center.x - origin.getX(), center.y - origin.getY(), center.z - origin.getZ());
        DomainDraw.set(sh, "Time", Interiors.seconds(partial));
        DomainDraw.set(sh, "Spread", spread);
        DomainDraw.set(sh, "Radius", radius);
        DomainDraw.set(sh, "Alpha", alpha);
        DomainDraw.set(sh, "Origin", (float) rel.x, (float) rel.y, (float) rel.z);
        DomainDraw.set(sh, "CamRel", (float) (cam.x - center.x), (float) (cam.y - center.y), (float) (cam.z - center.z));
        Matrix4f mv = new Matrix4f(e.getModelViewMatrix()).translate((float) (origin.getX() - cam.x), (float) (origin.getY() - cam.y), (float) (origin.getZ() - cam.z));
        DomainDraw.translucent();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-1f, -10f);
        DomainDraw.draw(m.vb, mv, e.getProjectionMatrix(), sh);
        RenderSystem.polygonOffset(0f, 0f);
        RenderSystem.disablePolygonOffset();
        DomainDraw.restore();
    }

    /** Top faces of every column within the radius (positions relative to {@code origin}), plus the risers down to lower neighbours. */
    private static BufferBuilder build(ClientLevel level, BlockPos origin, float radius) {
        int r = (int) Math.ceil(radius) + 1;
        int n = 2 * r + 1;
        float[] top = new float[n * n];
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                top[(dz + r) * n + dx + r] = Float.NaN;
                if (dx * dx + dz * dz > (radius + 1.5) * (radius + 1.5)) continue;
                top[(dz + r) * n + dx + r] = surface(level, origin.offset(dx, 0, dz));
            }
        }
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float lift = 0.012f;
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                float y = top[(dz + r) * n + dx + r];
                if (Float.isNaN(y)) continue;
                float yy = y + lift;
                // cull back-faces: quads wind counter-clockwise seen from above
                b.addVertex(dx, yy, dz).setColor(0, 0, 0, 255);
                b.addVertex(dx, yy, dz + 1).setColor(0, 0, 0, 255);
                b.addVertex(dx + 1, yy, dz + 1).setColor(0, 0, 0, 255);
                b.addVertex(dx + 1, yy, dz).setColor(0, 0, 0, 255);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int nx = dx + d.getStepX(), nz = dz + d.getStepZ();
                    float ny = Math.abs(nx) <= r && Math.abs(nz) <= r ? top[(nz + r) * n + nx + r] : Float.NaN;
                    float low = Float.isNaN(ny) ? y - 1 : ny;
                    if (low > y - 0.2f) continue;
                    low = Math.max(low, y - 4);
                    riser(b, dx, dz, d, yy, low + lift, lift);
                }
            }
        }
        return b;
    }

    private static void riser(BufferBuilder b, int x, int z, Direction d, float hi, float lo, float out) {
        float x0, z0, x1, z1;
        switch (d) {
            case NORTH -> { x0 = x + 1; z0 = z - out; x1 = x; z1 = z - out; }
            case SOUTH -> { x0 = x; z0 = z + 1 + out; x1 = x + 1; z1 = z + 1 + out; }
            case WEST -> { x0 = x - out; z0 = z; x1 = x - out; z1 = z + 1; }
            default -> { x0 = x + 1 + out; z0 = z + 1; x1 = x + 1 + out; z1 = z; }
        }
        b.addVertex(x0, hi, z0).setColor(255, 0, 0, 255);
        b.addVertex(x0, lo, z0).setColor(255, 0, 0, 255);
        b.addVertex(x1, lo, z1).setColor(255, 0, 0, 255);
        b.addVertex(x1, hi, z1).setColor(255, 0, 0, 255);
    }

    /** Height (relative to the column's start y) of the walkable top near {@code start}, or NaN when there is none within 7 blocks. */
    static float surface(ClientLevel level, BlockPos start) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 6; dy >= -8; dy--) {
            p.set(start.getX(), start.getY() + dy, start.getZ());
            BlockState s = level.getBlockState(p);
            VoxelShape sh = s.getCollisionShape(level, p);
            if (sh.isEmpty() && s.getFluidState().isEmpty()) continue;
            BlockPos above = p.above();
            BlockState sa = level.getBlockState(above);
            if (!sa.getCollisionShape(level, above).isEmpty() && sa.getCollisionShape(level, above).max(Direction.Axis.Y) > 0.2) continue;
            float h = sh.isEmpty() ? (float) s.getFluidState().getHeight(level, p) : (float) sh.max(Direction.Axis.Y);
            return dy + Math.min(1f, h);
        }
        return Float.NaN;
    }

    /** Faint lilac reflections of bodies on the ink, stretched from the feet toward the eye. */
    private static void reflections(RenderLevelStageEvent e, Minecraft mc, Vec3 center, float spread, Vec3 cam, float partial) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float time = Interiors.seconds(partial);
        boolean any = false;
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof LivingEntity) || en.isInvisible()) continue;
            Vec3 p = en.getPosition(partial);
            double dx = p.x - center.x, dz = p.z - center.z;
            if (dx * dx + dz * dz > spread * spread || !en.onGround() && en.getDeltaMovement().y != 0 && Math.abs(p.y - center.y) > 3) continue;
            double hc = cam.y - p.y;
            if (hc < 0.2) continue;
            Vec3 toCam = new Vec3(cam.x - p.x, 0, cam.z - p.z);
            double dist = toCam.length();
            if (dist < 0.5 || dist > 40) continue;
            toCam = toCam.scale(1 / dist);
            float h = en.getBbHeight();
            double len = dist * h / (hc + h);
            Vec3 side = new Vec3(-toCam.z, 0, toCam.x).scale(en.getBbWidth() * 0.55);
            double y = p.y + 0.03 - cam.y;
            int steps = 6;
            for (int i = 0; i < steps; i++) {
                double t0 = (double) i / steps, t1 = (double) (i + 1) / steps;
                float a0 = (float) (0.3 * (1 - t0)), a1 = (float) (0.3 * (1 - t1));
                double w0 = 1 + 0.15 * Math.sin(time * 4 + t0 * 9 + en.getId()), w1 = 1 + 0.15 * Math.sin(time * 4 + t1 * 9 + en.getId());
                Vec3 c0 = p.add(toCam.scale(len * t0)).subtract(cam), c1 = p.add(toCam.scale(len * t1)).subtract(cam);
                b.addVertex((float) (c0.x - side.x * w0), (float) y, (float) (c0.z - side.z * w0)).setColor(0.55f, 0.48f, 0.85f, a0);
                b.addVertex((float) (c1.x - side.x * w1), (float) y, (float) (c1.z - side.z * w1)).setColor(0.55f, 0.48f, 0.85f, a1);
                b.addVertex((float) (c1.x + side.x * w1), (float) y, (float) (c1.z + side.z * w1)).setColor(0.55f, 0.48f, 0.85f, a1);
                b.addVertex((float) (c0.x + side.x * w0), (float) y, (float) (c0.z + side.z * w0)).setColor(0.55f, 0.48f, 0.85f, a0);
                any = true;
            }
        }
        if (!any) {
            var m = b.build();
            if (m != null) m.close();
            return;
        }
        DomainDraw.translucent();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        DomainDraw.drawNow(b, new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        DomainDraw.restore();
    }

    /** The cinematic's ink_spread cue: spreading around the caster's start position. */
    static void cue(Vec3 at, float radius, float spread) {
        cueAt = at;
        cueRadius = radius;
        cueSpread = spread;
    }

    static void clear() {
        for (Mesh m : MESHES.values()) if (m.vb != null) m.vb.close();
        MESHES.clear();
        cueRadius = 0;
    }

    static boolean cinematicPlaying() {
        return CinematicDirector.active();
    }
}
