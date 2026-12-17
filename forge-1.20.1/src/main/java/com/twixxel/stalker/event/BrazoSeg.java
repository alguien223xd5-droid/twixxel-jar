package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Brazo con segmentos (M9 del addon, Tanda 74): la mano va en un punto y, desde ahi hasta el hombro (ancla), se ponen
 * segmentos (stalker_run_mano_seg) cada 1.5 bl para que el brazo se vea estirado. Lo usan el RUN que mete la mano y,
 * despues, la mano de la cabra por la ventana (G7).
 */
public final class BrazoSeg {
    private static final double STEP = 1.5, FIRST = 1.56;
    private final ServerLevel level;
    private final String segId;
    private final List<StalkerEntity> segs = new ArrayList<>();

    public BrazoSeg(ServerLevel level, String segId) {
        this.level = level;
        this.segId = segId;
    }

    /** yaw del addon para la mano/segmentos que apuntan en la direccion (dx, dz): ge(dz, -dx). */
    public static float yaw(double dx, double dz) {
        return (float) (Math.atan2(-dz, -dx) * 180 / Math.PI);
    }

    /** Pone la mano en n (mirando desde el ancla A) y los segmentos entre los dos. */
    public void update(StalkerEntity hand, Vec3 n, Vec3 A) {
        double r = n.x - A.x, a = n.z - A.z, i = Math.hypot(r, a);
        if (i < 0.001) i = 0.001;
        r /= i;
        a /= i;
        float c = yaw(r, a);
        if (hand != null && hand.isAlive()) EvUtil.move(hand, n, c);
        int want = Math.max(0, (int) Math.ceil((i - FIRST) / STEP));
        while (segs.size() < want) {
            StalkerEntity e = SpawnHelper.createScripted(level, segId, n, c);
            if (e == null) break;
            segs.add(e);
        }
        while (segs.size() > want) {
            StalkerEntity e = segs.remove(segs.size() - 1);
            if (e.isAlive()) e.discard();
        }
        for (int l = 0; l < segs.size(); l++) {
            double f = STEP * (l + 1);
            Vec3 u = new Vec3(n.x - r * f, n.y + (A.y - n.y) * Math.min(1, f / i), n.z - a * f);
            EvUtil.move(segs.get(l), u, c);
        }
    }

    public boolean owns(Entity e) {
        for (StalkerEntity s : segs) if (s == e) return true;
        return false;
    }

    public void clear() {
        for (StalkerEntity s : segs) if (s.isAlive()) s.discard();
        segs.clear();
    }
}
