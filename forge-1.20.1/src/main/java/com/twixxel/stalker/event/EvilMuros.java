package com.twixxel.stalker.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tanda 80 (7.6.6, twxEvMuro P66538): durante la persecucion del evil natural, cada 10 s aparece un muro invisible de
 * 3x3 (valla de ladrillo del nether, como el addon) a 5 bloques delante de cada victima. Se guardan en el mundo
 * (twxEvMuros) y se quitan al acabar el evento o al abrir el mundo.
 */
public final class EvilMuros extends SavedData {
    private final List<String> dims = new ArrayList<>();
    private final List<Long> pos = new ArrayList<>();

    private static EvilMuros get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(EvilMuros::load, EvilMuros::new, "twixxel_evil_muros");
    }

    private static EvilMuros load(CompoundTag t) {
        EvilMuros m = new EvilMuros();
        ListTag l = t.getList("m", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            m.dims.add(c.getString("d"));
            m.pos.add(c.getLong("p"));
        }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        for (int i = 0; i < pos.size(); i++) {
            CompoundTag c = new CompoundTag();
            c.putString("d", dims.get(i));
            c.putLong("p", pos.get(i));
            l.add(c);
        }
        tag.put("m", l);
        return tag;
    }

    private static boolean hueco(BlockState b) {
        return b.isAir() || !b.getFluidState().isEmpty() || b.is(Blocks.GRASS) || b.is(Blocks.TALL_GRASS) || b.is(Blocks.SNOW);
    }

    /** twxEvMuro: muro de 3x3 a 5 bloques delante del jugador (con relleno en diagonal). */
    public static void muro(ServerPlayer c) {
        ServerLevel l = c.serverLevel();
        Vec3 d = c.getLookAngle();
        double fx = d.x, fz = d.z, n = Math.hypot(fx, fz);
        if (n < 0.01) {
            double r = Math.toRadians(c.getYRot());
            fx = -Math.sin(r);
            fz = Math.cos(r);
        } else {
            fx /= n;
            fz /= n;
        }
        double cx = c.getX() + fx * 5, cz = c.getZ() + fz * 5, px = -fz, pz = fx;
        int y0 = (int) Math.floor(c.getY());
        Integer g = EvUtil.ground(l, cx, cz, c.getY());
        if (g != null && Math.abs(g - c.getY()) <= 3) y0 = g;
        EvilMuros m = get(l.getServer());
        String dim = l.dimension().location().toString();
        Set<Long> vis = new HashSet<>();
        for (int s = -1; s <= 1; s++) pon(l, m, dim, vis, Math.floor(cx + px * s), Math.floor(cz + pz * s), y0, false);
        if (Math.abs(px) > 0.2 && Math.abs(pz) > 0.2)
            for (int s = -1; s < 1; s++) pon(l, m, dim, vis, Math.floor(cx + px * (s + 0.5)), Math.floor(cz + pz * (s + 0.5)), y0, true);
        m.setDirty();
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, y0 + 1.5, cz, 1, 0, 0, 0, 0);
    }

    private static void pon(ServerLevel l, EvilMuros m, String dim, Set<Long> vis, double x, double z, int y0, boolean soloAire) {
        for (int k = 0; k < 3; k++) {
            BlockPos b = BlockPos.containing(x, y0 + k, z);
            if (!vis.add(b.asLong())) continue;
            BlockState st = l.getBlockState(b);
            if (soloAire ? !st.isAir() : !hueco(st)) continue;
            l.setBlock(b, Blocks.NETHER_BRICK_FENCE.defaultBlockState(), 3);
            m.dims.add(dim);
            m.pos.add(b.asLong());
        }
    }

    /** twxEvMurosQuitar: quita los muros que siguen siendo vallas. */
    public static void quitar(MinecraftServer s) {
        if (s == null) return;
        EvilMuros m = get(s);
        if (m.pos.isEmpty()) return;
        for (int i = 0; i < m.pos.size(); i++) {
            ServerLevel l = s.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(m.dims.get(i))));
            if (l == null) continue;
            BlockPos b = BlockPos.of(m.pos.get(i));
            if (l.getBlockState(b).is(Blocks.NETHER_BRICK_FENCE)) l.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        }
        m.dims.clear();
        m.pos.clear();
        m.setDirty();
    }

    @SubscribeEvent
    public void onStarted(ServerStartedEvent ev) {
        quitar(ev.getServer());           // los eventos no sobreviven a recargar el mundo
    }
}
