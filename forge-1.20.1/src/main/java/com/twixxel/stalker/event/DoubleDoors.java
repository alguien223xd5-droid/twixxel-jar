package com.twixxel.stalker.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Buscador de PUERTAS DOBLES 2x2 repartido en varios ticks (__rtp.buscar del addon, Tanda 74).
 * Recorre los chunks cargados de la zona (sin cargar ninguno), unos pocos por tick, y salta las secciones de 16x16x16
 * que no tienen ninguna puerta en su paleta. Al terminar llama al callback con los pares de puertas (mitad de abajo) que
 * estan juntas en X o en Z. Radio 100 = ~170 chunks = ~40 ticks.
 */
public final class DoubleDoors {
    /** Par de puertas: a = la de abajo-izquierda (mitad inferior), la otra esta en a + (ax, 0, az). */
    public record Pair(BlockPos a, int ax, int az) {
    }

    private static final int CHUNKS_PER_TICK = 4;

    private static final class Job {
        ServerLevel level;
        int x0, x1, z0, z1, y0, y1;
        int cx0, cz0, cw, ch, idx;
        final List<BlockPos> doors = new ArrayList<>();
        Consumer<List<Pair>> cb;
    }

    private static final List<Job> JOBS = new ArrayList<>();

    public DoubleDoors() {          // instancia solo para el bus de eventos
    }

    /** Hay alguna busqueda en curso? */
    public static boolean busy() {
        return !JOBS.isEmpty();
    }

    /** Busca alrededor de center (radio horizontal r, alturas center.y+dyMin..+dyMax). El callback corre en el hilo del servidor. */
    public static void search(ServerLevel l, Vec3 center, int r, int dyMin, int dyMax, Consumer<List<Pair>> cb) {
        Job j = new Job();
        j.level = l;
        int cx = (int) Math.floor(center.x), cy = (int) Math.floor(center.y), cz = (int) Math.floor(center.z);
        j.x0 = cx - r;
        j.x1 = cx + r;
        j.z0 = cz - r;
        j.z1 = cz + r;
        j.y0 = Math.max(l.getMinBuildHeight(), cy + dyMin);
        j.y1 = Math.min(l.getMaxBuildHeight() - 1, cy + dyMax);
        j.cx0 = j.x0 >> 4;
        j.cz0 = j.z0 >> 4;
        j.cw = (j.x1 >> 4) - j.cx0 + 1;
        j.ch = (j.z1 >> 4) - j.cz0 + 1;
        j.cb = cb;
        JOBS.add(j);
    }

    private static boolean lowerDoor(BlockState s) {
        return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** Revisa un chunk del trabajo; true si ya no quedan. */
    private static boolean step(Job j) {
        if (j.idx >= j.cw * j.ch) return true;
        int ci = j.idx++;
        int chx = j.cx0 + ci % j.cw, chz = j.cz0 + ci / j.cw;
        LevelChunk ch = j.level.getChunkSource().getChunkNow(chx, chz);
        if (ch == null) return j.idx >= j.cw * j.ch;
        LevelChunkSection[] secs = ch.getSections();
        for (int si = 0; si < secs.length; si++) {
            LevelChunkSection sec = secs[si];
            if (sec == null || sec.hasOnlyAir()) continue;
            int sy = j.level.getSectionYFromSectionIndex(si) << 4;
            if (sy + 15 < j.y0 || sy > j.y1) continue;
            if (!sec.maybeHas(DoubleDoors::lowerDoor)) continue;
            for (int ly = 0; ly < 16; ly++) {
                int y = sy + ly;
                if (y < j.y0 || y > j.y1) continue;
                for (int lx = 0; lx < 16; lx++) {
                    int x = (chx << 4) + lx;
                    if (x < j.x0 || x > j.x1) continue;
                    for (int lz = 0; lz < 16; lz++) {
                        int z = (chz << 4) + lz;
                        if (z < j.z0 || z > j.z1) continue;
                        if (lowerDoor(sec.getBlockState(lx, ly, lz))) j.doors.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return j.idx >= j.cw * j.ch;
    }

    private static List<Pair> pairs(List<BlockPos> doors) {
        Set<BlockPos> set = new HashSet<>(doors);
        List<Pair> out = new ArrayList<>();
        for (BlockPos d : doors) {
            if (set.contains(d.offset(1, 0, 0))) out.add(new Pair(d, 1, 0));
            if (set.contains(d.offset(0, 0, 1))) out.add(new Pair(d, 0, 1));
        }
        return out;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || JOBS.isEmpty()) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Job j = JOBS.get(0);                                       // de uno en uno
        boolean done = false;
        try {
            for (int i = 0; i < CHUNKS_PER_TICK && !done; i++) done = step(j);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] puertas dobles: error", ex);
            done = true;
        }
        if (!done) return;
        JOBS.remove(0);
        try {
            j.cb.accept(pairs(j.doors));
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] puertas dobles (callback): error", ex);
        }
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        JOBS.clear();
    }
}
