package net.mrbt0907.weather2.util;

import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import net.mrbt0907.weather2.config.ConfigMisc;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public final class HailBlockFilter {
    private static String cachedSpec = "";
    private static boolean restricted;
    private static boolean blacklistMode;
    private static Set<ResourceLocation> allowed = Collections.emptySet();

    private HailBlockFilter() {
    }

    public static boolean canBreak(Block block) {
        if (block == null) return false;
        refreshCache(ConfigMisc.hail_break_blocks, ConfigMisc.hail_break_blocks_blacklist);
        if (!restricted) return true;
        ResourceLocation id = block.getRegistryName();
        if (blacklistMode) return id == null || !allowed.contains(id);
        return id != null && allowed.contains(id);
    }

    public static Set<ResourceLocation> parseBlockIds(String spec) {
        if (spec == null || spec.trim().isEmpty()) return Collections.emptySet();
        Set<ResourceLocation> parsed = new HashSet<>();
        for (String raw : spec.split("[,;\\s]+")) {
            String value = raw.trim();
            if (value.isEmpty()) continue;
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id != null) parsed.add(id);
        }
        return parsed;
    }

    private static void refreshCache(String spec, boolean blacklist) {
        if (Objects.equals(spec, cachedSpec) && blacklistMode == blacklist) return;
        cachedSpec = spec;
        blacklistMode = blacklist;
        restricted = spec != null && !spec.trim().isEmpty();
        allowed = parseBlockIds(spec);
    }
}
