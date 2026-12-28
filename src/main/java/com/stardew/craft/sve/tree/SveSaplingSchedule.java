package com.stardew.craft.sve.tree;

import com.stardew.craft.core.ModDimensions;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/** Overworld saved data is shared by both growing dimensions. Never load a chunk just to grow a tree. */
public final class SveSaplingSchedule {
    private int scheduledDay = Integer.MIN_VALUE;
    private final Map<GlobalPos, List<GlobalPos>> pending = new LinkedHashMap<>();

    public static boolean supports(ResourceKey<Level> dimension) {
        return ModDimensions.STARDEW_VALLEY.equals(dimension) || ModDimensions.GINGER_ISLAND.equals(dimension);
    }

    public <T> void tick(MinecraftServer server, int day, Map<GlobalPos, T> saplings,
                         ToIntFunction<T> lastDay, Growth<T> growth) {
        if (day != scheduledDay) {
            scheduledDay = day;
            pending.clear();
            for (var entry : saplings.entrySet()) {
                GlobalPos root = entry.getKey();
                if (!supports(root.dimension()) || lastDay.applyAsInt(entry.getValue()) >= day) continue;
                // One loaded-state check per waiting chunk, even on a densely planted farm.
                var chunk = GlobalPos.of(root.dimension(), new ChunkPos(root.pos()).getWorldPosition());
                pending.computeIfAbsent(chunk, ignored -> new ArrayList<>()).add(root);
            }
        }
        if (pending.isEmpty()) return;
        for (var iterator = pending.entrySet().iterator(); iterator.hasNext(); ) {
            var chunk = iterator.next();
            ServerLevel level = server.getLevel(chunk.getKey().dimension());
            if (level == null || !level.isLoaded(chunk.getKey().pos())) continue;
            // Growing one tree can remove or replace other entries in the saved map.
            for (GlobalPos root : chunk.getValue()) {
                T entry = saplings.get(root);
                if (entry == null || lastDay.applyAsInt(entry) >= day) continue;
                growth.advance(level, root, entry);
            }
            iterator.remove();
        }
    }

    @FunctionalInterface
    public interface Growth<T> {
        void advance(ServerLevel level, GlobalPos position, T entry);
    }
}
