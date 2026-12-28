package com.stardew.craft.sve.animal;

import com.stardew.craft.model.ModelAnimation;

/** Client-side stride integrator. Action start times come from the server, not render frames. */
final class SveAnimalMotion {
    static final int BITE_TICKS = 20;
    static final int HEART_TICKS = 28;
    static final long ASLEEP_ON_LOAD = Long.MAX_VALUE;
    private double x = Double.NaN, z, step, phase;
    private boolean quick;

    void move(double nextX, double nextZ, boolean camel, boolean baby) {
        double distance = Math.hypot(nextX - x, nextZ - z);
        x = nextX;
        z = nextZ;
        if (!(distance > .001 && distance < .6)) { // first sample, idle or relocation
            step = 0;
            quick = false;
            return;
        }
        double threshold = baby ? .052 : .085;
        quick = distance > threshold * (quick ? .8 : 1.1);
        double stride = camel ? (baby ? .77 : 1.34) : (baby ? .32 : .52);
        step = Math.min(.19, distance / (quick ? stride * 1.35 : stride));
        phase = (phase + step) % 1;
    }

    static int heartFrame(long elapsed) {
        if (elapsed < 0 || elapsed >= HEART_TICKS) return -1;
        if (elapsed < 4) return (int) elapsed;
        return elapsed < 24 ? 20 + (int) (elapsed - 4) / 5 : 27 - (int) elapsed;
    }

    ModelAnimation sample(boolean camel, int seed, long tick, float partial, long rest, long eating, long pet) {
        double now = tick + (double) partial;
        double restTime = Math.max(0, (now + 1 - Math.abs(rest)) / 20);
        double settle = camel ? 1.6 : 1.1;
        if (rest > 0) {
            if (rest == ASLEEP_ON_LOAD) return ModelAnimation.loop("sleep").withTime((now + Math.floorMod(seed, 64)) / 20);
            return restTime < settle ? ModelAnimation.at("settle", restTime)
                    : ModelAnimation.loop("sleep").withTime(restTime - settle);
        }
        if (rest < 0 && restTime < (camel ? 1.3 : .85)) return ModelAnimation.at("wake", restTime);
        if (eating >= 0 && now - eating < BITE_TICKS) return ModelAnimation.at("eat", Math.max(0, now - eating) / 20);
        if (pet >= 0 && now - pet < 24 && step == 0) return ModelAnimation.at("pet", Math.max(0, now - pet) / 20);
        if (step > 0) {
            double time = phase - step * (1 - partial);
            return ModelAnimation.loop(quick ? "follow" : "walk").withTime(time < 0 ? time + 1 : time);
        }
        // Offset individuals so a whole barn doesn't flick its ears at once.
        double local = (now + Math.floorMod(seed, 360)) % 360;
        if (local < 48) return ModelAnimation.at(camel ? "shake" : "preen", local / 20);
        if (local >= 180 && local < 232) return ModelAnimation.at("look", (local - 180) / 20);
        return ModelAnimation.loop("idle").withTime(local / 20);
    }
}
