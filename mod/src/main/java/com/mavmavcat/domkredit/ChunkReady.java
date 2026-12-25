package com.mavmavcat.domkredit;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.function.LongPredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Можно ли строить в чанке прямо сейчас, не останавливая игру.
 *
 * <p>{@code level.hasChunk} на сервере отвечает «да» уже тогда, когда чанк только заказан, а соседних может не быть вовсе. Любое
 * обращение к такому чанку (забор смотрит на соседа, дерево свисает через границу) заставляет игровой поток ждать, пока чанк
 * сгенерируется: отсюда были остановки на несколько секунд во время стройки. Поэтому строим, только когда сам чанк и все восемь
 * соседних уже в памяти. Любой чанк, который видит игрок, этому условию удовлетворяет.
 */
public final class ChunkReady {
    private ChunkReady() {
    }

    /** Чанк уже в памяти (а не просто заказан). */
    public static boolean has(ServerLevel level, int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
    }

    public static boolean ready(ServerLevel level, long k) {
        int cx = ChunkPos.getX(k);
        int cz = ChunkPos.getZ(k);
        if (!has(level, cx, cz)) {
            return false;
        }

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !has(level, cx + dx, cz + dz)) {
                    return false;
                }
            }
        }

        return true;
    }

    /** Загрузился чанк: готовым к стройке мог стать он сам или любой его сосед. */
    public static void loaded(long k, LongPredicate wanted, LongOpenHashSet queued, LongArrayFIFOQueue queue) {
        int cx = ChunkPos.getX(k);
        int cz = ChunkPos.getZ(k);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long q = ChunkPos.asLong(cx + dx, cz + dz);
                if (wanted.test(q) && queued.add(q)) {
                    queue.enqueue(q);
                }
            }
        }
    }
}
