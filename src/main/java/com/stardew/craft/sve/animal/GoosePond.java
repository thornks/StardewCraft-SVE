package com.stardew.craft.sve.animal;

import com.stardew.craft.animal.rule.DuckSwimmingRules;
import com.stardew.craft.animal.runtime.LivestockHomes;
import com.stardew.craft.animal.runtime.LivestockOutdoors;
import com.stardew.craft.animal.runtime.LivestockProjection;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.animal.runtime.LivestockWorldData;
import com.stardew.craft.building.runtime.BuildingRecord;
import com.stardew.craft.building.runtime.BuildingWorldData;
import com.stardew.craft.farm.FarmInstance;
import com.stardew.craft.sve.mixin.LivestockOutdoorsInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.UUID;

/** Short, server-authoritative swimming excursions. Only a dry landing is a durable animal location. */
final class GoosePond {
    private static final int HOP = 11;
    private static final int PADDLE = 18;
    private static final int MAX_RANGE = 5;
    private static final int[] HEIGHTS = {-1, 0};
    private BlockPos bank, cell, destination;
    private UUID homeId;
    private Vec3 origin, lastPosition;
    private int elapsed, returnAt, nextSeek;
    private boolean leaving;
    private boolean emergency;

    boolean active() { return cell != null; }

    boolean controls(GooseEntity bird, LivestockRecord animal) {
        return active() && homeId.equals(animal.home()) && bird.position().distanceToSqr(lastPosition) <= .25;
    }

    private record Pool(ServerLevel level, GooseEntity bird, FarmInstance farm, BuildingRecord home) {
        boolean permitted(BlockPos p) {
            return level.hasChunkAt(p) && farm.containsColumn(p) && !LivestockHomes.bounds(home).contains(p)
                    && BuildingWorldData.get(level.getServer()).occupying(level.dimension().location(), p) == null;
        }

        boolean dry(BlockPos p) {
            return permitted(p) && LivestockOutdoorsInvoker.sve$standable(level, farm, p, bird.getDimensions(bird.getPose()));
        }

        boolean wet(BlockPos p) {
            if (!permitted(p)) return false;
            var fluid = level.getFluidState(p);
            return fluid.is(FluidTags.WATER) && fluid.isSource() && level.getFluidState(p.above()).isEmpty()
                    && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && clear(surface(p), surface(p), 0);
        }

        Vec3 surface(BlockPos p) {
            return p.getBottomCenter().add(0, level.getFluidState(p).getHeight(level, p), 0);
        }

        boolean clear(Vec3 start, Vec3 end, double lift) {
            var body = bird.getDimensions(bird.getPose());
            var swept = body.makeBoundingBox(start.x, Math.max(start.y, end.y), start.z)
                    .expandTowards(end.x - start.x, lift, end.z - start.z);
            return !level.getBlockCollisions(bird, swept).iterator().hasNext();
        }

        boolean free(BlockPos p, Vec3 point) {
            var box = bird.getDimensions(bird.getPose()).makeBoundingBox(point.x, point.y, point.z);
            return level.getEntities(bird, box.inflate(2.5, 1, 2.5), other ->
                    other.isAlive() && (other instanceof GooseEntity goose && p.equals(goose.pond().destination)
                            || other.isPushable() && other.getBoundingBox().intersects(box))).isEmpty();
        }

        boolean hop(BlockPos shore, BlockPos water, boolean out) {
            var middle = new BlockPos((shore.getX() + water.getX()) >> 1, water.getY(),
                    (shore.getZ() + water.getZ()) >> 1);
            boolean adjacent = Math.abs(shore.getX() - water.getX()) + Math.abs(shore.getZ() - water.getZ()) == 1;
            return dry(shore) && (out && adjacent || wet(middle)) && wet(water)
                    && clear(shore.getBottomCenter(), surface(water), .22)
                    && (out ? free(shore, shore.getBottomCenter()) : free(water, surface(water)));
        }
    }

    boolean seek(ServerLevel level, GooseEntity bird, FarmInstance farm, BuildingRecord home, LivestockRecord animal) {
        if (active() || bird.tickCount < nextSeek || !bird.onGround() || !bird.getNavigation().isDone()
                || bird.isEmoteActive() || bird.isSveEating()) return false;
        var start = bird.blockPosition();
        var def = animal.species().definition();
        if (def == null || !DuckSwimmingRules.canSeekWater(def.canSwim(), animal.care().petted(),
                !LivestockHomes.bounds(home).contains(start), LivestockOutdoors.mayLeave(level, home.id()),
                farm.containsColumn(start))) return false;
        var pool = new Pool(level, bird, farm, home);
        if (!pool.dry(start)) return false;
        for (var dir : Direction.Plane.HORIZONTAL) {
            for (int dy : HEIGHTS) {
                var far = start.relative(dir, 2).offset(0, dy, 0);
                if (!pool.hop(start, far, false) || !pool.clear(bird.position(), pool.surface(far), .22)) continue;
                bank = cell = start;
                homeId = home.id();
                returnAt = bird.tickCount + 240 + bird.getRandom().nextInt(240);
                moveTo(bird, far, pool.surface(far), "enter_water");
                return true;
            }
        }
        // Failed searches are staggered; even in a dense coop only ask for two real paths per scan.
        if (bird.getRandom().nextInt(6) != 0) return false;
        nextSeek = bird.tickCount + 80;
        int paths = 0;
        for (var p : BlockPos.withinManhattan(start.below(), 5, 1, 5)) {
            if (!level.hasChunkAt(p) || !level.getFluidState(p).is(FluidTags.WATER)) continue;
            for (var dir : Direction.Plane.HORIZONTAL) {
                var far = p.relative(dir);
                for (int dy : HEIGHTS) {
                    var shore = p.relative(dir.getOpposite()).offset(0, -dy, 0);
                    if (shore.equals(start) || !pool.hop(shore, far, false)) continue;
                    if (LivestockOutdoors.navigate(bird, farm, home, shore.immutable(), true)) {
                        nextSeek = bird.tickCount + 10;
                        return true;
                    }
                    if (++paths >= 2) return false;
                }
            }
        }
        return false;
    }

    private void moveTo(GooseEntity bird, BlockPos target, Vec3 end, String clip) {
        destination = target.immutable();
        lastPosition = origin = bird.position();
        elapsed = 0;
        Vec3 delta = end.subtract(origin);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        bird.setYRot(yaw);
        bird.setYHeadRot(yaw);
        bird.setYBodyRot(yaw);
        bird.waterPose(clip);
        bird.getNavigation().stop();
        bird.setDeltaMovement(Vec3.ZERO);
    }

    private void stop(GooseEntity bird) {
        destination = cell = bank = null;
        lastPosition = origin = null;
        homeId = null;
        leaving = emergency = false;
        nextSeek = bird.tickCount + 160;
        bird.waterPose("");
    }

    private void floatHere(GooseEntity bird) {
        destination = null;
        elapsed = 0;
        bird.waterPose("float");
    }

    private void move(GooseEntity bird, Vec3 point) {
        bird.setPos(point);
        lastPosition = point;
    }

    private void paddle(Pool pool) {
        var rng = pool.bird.getRandom();
        var side = Direction.Plane.HORIZONTAL.getRandomDirection(rng);
        for (int i = 0; i < 4; i++, side = side.getClockWise()) {
            var next = cell.relative(side);
            if (next.distManhattan(bank) > MAX_RANGE || !pool.wet(next)) continue;
            var end = pool.surface(next);
            if (pool.free(next, end) && pool.clear(pool.bird.position(), end, 0)) {
                moveTo(pool.bird, next, end, "swim");
                return;
            }
        }
    }

    private record Step(BlockPos pos, BlockPos first) {}

    // Recompute a bounded connected route home. Ignore tempting shores across a fence.
    private void returnToBank(Pool pool) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<Step>();
        seen.add(cell);
        queue.add(new Step(cell, null));
        Step alternate = null;
        BlockPos safeBank = null;
        int routes = 0;
        while (!queue.isEmpty()) {
            var step = queue.remove();
            var p = step.pos;
            if (!emergency && (p.getX() == bank.getX() || p.getZ() == bank.getZ())
                    && Math.abs(p.getX() - bank.getX()) + Math.abs(p.getZ() - bank.getZ()) == 2
                    && pool.hop(bank, p, true)) {
                headForShore(pool, step);
                return;
            }
            for (var dir : Direction.Plane.HORIZONTAL) {
                var next = p.relative(dir);
                // A new fence, a drained cell or another animal may have blocked the original bank.
                // Do not land across an enclosure unless the host can find a dry path home.
                if (alternate == null && routes < 3 && (elapsed >= 20 || emergency)) {
                    var edge = pool.wet(next) ? next.relative(dir) : next;
                    for (int dy : HEIGHTS) {
                        var candidate = edge.offset(0, -dy, 0);
                        if (!pool.hop(candidate, p, true)) continue;
                        routes++;
                        if (LivestockOutdoors.reachableHome(pool.level, pool.farm, pool.home, candidate,
                                pool.bird.getDimensions(pool.bird.getPose())) != null) {
                            alternate = step;
                            safeBank = candidate;
                            break;
                        }
                    }
                }
                if (next.distManhattan(bank) > MAX_RANGE || !seen.add(next) || !pool.wet(next)) continue;
                Vec3 end = pool.surface(next);
                if (pool.clear(pool.surface(p), end, 0) && (step.first != null || pool.free(next, end))) {
                    queue.add(new Step(next, step.first == null ? next : step.first));
                }
            }
        }
        if (alternate != null) {
            bank = safeBank;
            emergency = false;
            headForShore(pool, alternate);
        }
    }

    private void headForShore(Pool pool, Step step) {
        if (step.first == null) moveTo(pool.bird, bank, bank.getBottomCenter(), "leave_water");
        else moveTo(pool.bird, step.first, pool.surface(step.first), "swim");
    }

    boolean tick(ServerLevel level, GooseEntity bird) {
        if (!active() && !bird.isInWater()) return false;
        // A transfer/recall wins over an unfinished hop. Do not overwrite the new position.
        if (lastPosition != null && bird.position().distanceToSqr(lastPosition) > .25) {
            stop(bird);
            return false;
        }
        var data = LivestockWorldData.get(level.getServer());
        var animal = data.find(bird.getUUID());
        var buildings = BuildingWorldData.get(level.getServer());
        var home = animal == null ? null : buildings.find(active() ? homeId : animal.home());
        if (home == null || animal == null || !animal.livesIn(home) || LivestockHomes.suspended(buildings, home)
                || !home.dimension().equals(level.dimension().location()) || !animal.species().hasDefaultBehavior()) {
            stop(bird);
            return false;
        }
        var farm = LivestockOutdoors.farm(level.getServer(), home);
        if (farm == null || !farm.containsColumn(active() ? cell : bird.blockPosition())) {
            stop(bird);
            return false;
        }
        var pool = new Pool(level, bird, farm, home);
        if (!active()) {
            // A push or a re-created projection can put an unpetted goose in water. Only let
            // it recover to land, never initiate a swim or grant any care for this case.
            BlockPos surface = bird.blockPosition();
            for (int depth = 0; depth < 4 && level.getFluidState(surface.above()).is(FluidTags.WATER); depth++) {
                surface = surface.above();
            }
            if (!pool.wet(surface) || !pool.clear(bird.position(), pool.surface(surface), 0)) return false;
            cell = bank = surface;
            homeId = home.id();
            emergency = leaving = true;
            bird.setGrazing(false);
            move(bird, pool.surface(cell));
            floatHere(bird);
        }
        if (bird.tickCount % 20 == 0) LivestockProjection.refresh(bird, animal);
        bird.getNavigation().stop();
        bird.setDeltaMovement(Vec3.ZERO);
        leaving |= bird.tickCount >= returnAt || !animal.care().petted() || !animal.species().definition().canSwim()
                || !LivestockOutdoors.mayLeave(level, homeId);
        elapsed++;

        if (destination != null) {
            boolean entering = !emergency && cell.equals(bank), exiting = !emergency && destination.equals(bank);
            boolean hop = entering || exiting;
            boolean valid = hop ? pool.hop(bank, entering ? destination : cell, exiting)
                    : pool.wet(destination) && pool.clear(origin, pool.surface(destination), 0)
                    && pool.free(destination, pool.surface(destination));
            if (!valid || entering && leaving) {
                move(bird, origin);
                if (entering) stop(bird);
                else floatHere(bird);
                return true;
            }
            Vec3 end = exiting ? bank.getBottomCenter() : pool.surface(destination);
            int duration = hop ? HOP : PADDLE;
            move(bird, origin.lerp(end, Math.min(1, (double) elapsed / duration)));
            if (elapsed >= duration) {
                cell = destination;
                if (hop) {
                    level.sendParticles(ParticleTypes.SPLASH, end.x, end.y, end.z, 7, .21, .04, .21, .035);
                    bird.playSound(SoundEvents.GENERIC_SPLASH, .32F, bird.isBaby() ? 1.35F : 1.1F);
                }
                if (exiting) {
                    data.put(LivestockOutdoors.environment(level, home, animal, cell));
                    stop(bird);
                } else floatHere(bird);
            }
            return true;
        }

        if (!pool.wet(cell)) {
            // The player drained the pond or placed a block under the bird.
            stop(bird);
            return false;
        }
        if (leaving) {
            if (elapsed == 1 || elapsed % 20 == 0) returnToBank(pool);
        } else if (elapsed >= 16 && elapsed % 8 == 0 && bird.getRandom().nextInt(3) == 0) {
            paddle(pool);
        }
        return true;
    }
}
