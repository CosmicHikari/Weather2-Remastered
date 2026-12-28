package net.mrbt0907.weather2.weather.storm;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RotatedPillarBlock;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

public final class TornadoStripping {
    private static final String[] LOG_LIKE_SUFFIXES = {"_log", "_wood", "_stem", "_hyphae"};

    private TornadoStripping() {
    }

    public static ResourceLocation strippedId(ResourceLocation original) {
        if (original == null) return null;
        String path = original.getPath();
        if (path.startsWith("stripped_")) return null;
        boolean logLike = false;
        for (String suffix : LOG_LIKE_SUFFIXES) {
            if (path.endsWith(suffix)) {
                logLike = true;
                break;
            }
        }
        if (!logLike) return null;
        return new ResourceLocation(original.getNamespace(), "stripped_" + path);
    }

    public static BlockState strippedState(BlockState state) {
        if (state == null) return null;
        Block original = state.getBlock();
        ResourceLocation id = original.getRegistryName();
        ResourceLocation strippedId = strippedId(id);
        if (strippedId == null) return null;
        Block stripped = ForgeRegistries.BLOCKS.getValue(strippedId);
        if (stripped == null || stripped == original || stripped == Blocks.AIR) return null;

        BlockState result = stripped.defaultBlockState();
        if (state.hasProperty(RotatedPillarBlock.AXIS) && result.hasProperty(RotatedPillarBlock.AXIS))
            result = result.setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS));
        return result;
    }
}
