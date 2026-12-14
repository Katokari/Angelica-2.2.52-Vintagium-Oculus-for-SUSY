package com.gtnewhorizons.angelica.dynamiclights;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.math.AxisAlignedBB;

import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Manages deferred chunk rebuilds for dynamic lights with optional camera frustum culling.
 */
public class ChunkRebuildManager {

    private final Long2IntOpenHashMap pendingRebuilds = new Long2IntOpenHashMap();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    private static int maxTicksWaiting = 100;

    private final LongArrayList candidates = new LongArrayList();
    private final LongArrayList toRebuild = new LongArrayList();
    private final LongArrayList toIncrement = new LongArrayList();

    public static long packChunkPos(int x, int y, int z) {
        return ((long) (x & 0x3FFFFF) << 42) | ((long) (z & 0x3FFFFF) << 20) | (long) (y & 0xFFFFF);
    }

    public static int unpackX(long packed) {
        int raw = (int) (packed >>> 42);
        return (raw << 10) >> 10;
    }

    public static int unpackZ(long packed) {
        int raw = (int) ((packed >>> 20) & 0x3FFFFFL);
        return (raw << 10) >> 10;
    }

    public static int unpackY(long packed) {
        int raw = (int) (packed & 0xFFFFFL);
        return (raw << 12) >> 12;
    }

    public static void setMaxTicksWaiting(int ticks) {
        maxTicksWaiting = Math.max(20, Math.min(ticks, 600));
    }

    public void requestRebuild(int x, int y, int z) {
        if (y < 0 || y >= 16) {
            return;
        }
        final long packed = packChunkPos(x, y, z);
        lock.writeLock().lock();
        try {
            if (!pendingRebuilds.containsKey(packed)) {
                pendingRebuilds.put(packed, 0);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void processVisible(ICamera camera) {
        SodiumWorldRenderer renderer = SodiumWorldRenderer.getInstance();
        if (renderer == null) {
            return;
        }
        candidates.clear();
        toRebuild.clear();
        toIncrement.clear();

        lock.readLock().lock();
        try {
            if (pendingRebuilds.isEmpty()) {
                return;
            }
            ObjectIterator<Long2IntMap.Entry> iterator = pendingRebuilds.long2IntEntrySet().fastIterator();
            while (iterator.hasNext()) {
                Long2IntMap.Entry entry = iterator.next();
                long packed = entry.getLongKey();
                int ticksWaiting = entry.getIntValue();
                if (camera == null || ticksWaiting >= maxTicksWaiting) {
                    toRebuild.add(packed);
                } else {
                    candidates.add(packed);
                }
            }
        } finally {
            lock.readLock().unlock();
        }

        for (int i = 0; i < candidates.size(); i++) {
            long packed = candidates.getLong(i);
            int x = unpackX(packed) << 4;
            int y = unpackY(packed) << 4;
            int z = unpackZ(packed) << 4;
            if (camera.isBoundingBoxInFrustum(new AxisAlignedBB(x, y, z, x + 16, y + 16, z + 16))) {
                toRebuild.add(packed);
            } else {
                toIncrement.add(packed);
            }
        }

        if (!toRebuild.isEmpty() || !toIncrement.isEmpty()) {
            lock.writeLock().lock();
            try {
                LongIterator rebuildIter = toRebuild.iterator();
                while (rebuildIter.hasNext()) {
                    pendingRebuilds.remove(rebuildIter.nextLong());
                }
                LongIterator incIter = toIncrement.iterator();
                while (incIter.hasNext()) {
                    long packed = incIter.nextLong();
                    if (pendingRebuilds.containsKey(packed)) {
                        pendingRebuilds.put(packed, pendingRebuilds.get(packed) + 1);
                    }
                }
            } finally {
                lock.writeLock().unlock();
            }
        }

        for (int i = 0; i < toRebuild.size(); i++) {
            long packed = toRebuild.getLong(i);
            renderer.scheduleRebuildForChunk(unpackX(packed), unpackY(packed), unpackZ(packed), false);
        }
    }

    public void clear() {
        lock.writeLock().lock();
        try {
            pendingRebuilds.clear();
        } finally {
            lock.writeLock().unlock();
        }
    }
}
