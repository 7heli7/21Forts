package com.gurennya.twentyoneforts.core.town;

import net.minecraft.nbt.CompoundTag;

import java.util.Optional;

public record WarWindow(int startMinuteUtc, int durationMinutes) {

    public static final WarWindow SERVER_DEFAULT = new WarWindow(19 * 60, 120);

    public WarWindow {
        startMinuteUtc = Math.floorMod(startMinuteUtc, 1440);
        durationMinutes = Math.max(30, Math.min(360, durationMinutes));
    }

    public int endMinuteUtc() {
        return startMinuteUtc + durationMinutes;
    }

    /**
     * Ищет пересечение двух окон боя (с учётом возможного перехода через полночь).
     */
    public static Optional<WarWindow> findOverlap(WarWindow a, WarWindow b) {
        for (int shiftB = -1440; shiftB <= 1440; shiftB += 1440) {
            int start = Math.max(a.startMinuteUtc, b.startMinuteUtc + shiftB);
            int end = Math.min(a.endMinuteUtc(), b.endMinuteUtc() + shiftB);
            if (end - start >= 30) {
                return Optional.of(new WarWindow(start, end - start));
            }
        }
        return Optional.empty();
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("start", startMinuteUtc);
        tag.putInt("dur", durationMinutes);
        return tag;
    }

    public static WarWindow fromNbt(CompoundTag tag) {
        return new WarWindow(tag.getInt("start"), tag.getInt("dur"));
    }
}