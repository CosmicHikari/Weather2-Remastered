package net.mrbt0907.weather2.util;

import net.minecraft.util.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public final class DimensionChanceMultipliers {
    public static final double MAX_MULTIPLIER = 10.0D;

    private DimensionChanceMultipliers() {
    }

    public static Map<String, Double> parse(String spec) {
        Map<String, Double> result = new HashMap<>();
        if (spec == null || spec.trim().isEmpty()) return result;
        for (String raw : spec.split("[,;]")) {
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            String[] parts = entry.split("\\s*=\\s*", 2);
            if (parts.length != 2) continue;
            ResourceLocation dimensionId = ResourceLocation.tryParse(parts[0].trim());
            if (dimensionId == null) continue;
            double multiplier;
            try {
                multiplier = Double.parseDouble(parts[1].trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (!Double.isFinite(multiplier) || multiplier < 0.0D) continue;
            result.put(dimensionId.toString(), Math.min(multiplier, MAX_MULTIPLIER));
        }
        return result;
    }

    public static double multiplierFor(String spec, ResourceLocation dimension) {
        if (dimension == null) return 1.0D;
        Double multiplier = parse(spec).get(dimension.toString());
        return multiplier == null ? 1.0D : multiplier;
    }

    public static int applyDailyChance(int baseChance, String spec, ResourceLocation dimension) {
        if (dimension == null || spec == null || spec.trim().isEmpty()) return baseChance;
        Double multiplier = parse(spec).get(dimension.toString());
        if (multiplier == null) return baseChance;
        double adjusted = baseChance * multiplier;
        if (!Double.isFinite(adjusted)) return baseChance;
        return (int) Math.round(Math.max(0.0D, Math.min(100.0D, adjusted)));
    }
}
