package net.mrbt0907.weather2.client.radar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.client.event.ClientTickHandler;
import net.mrbt0907.weather2.client.radar.physics.RadarPpi;
import net.mrbt0907.weather2.client.radar.physics.RadarScanner;
import net.mrbt0907.weather2.client.radar.physics.RadarShapes;
import net.mrbt0907.weather2.weather.storm.FrontObject;
import net.mrbt0907.weather2.weather.storm.StormObject;
import net.mrbt0907.weather2.weather.storm.WeatherObject;

// idk but it works and I'm sure it has more bugs than anything else
@SideOnly(Side.CLIENT)
public class RadarReflectivity {
	public static class StormSnap {
		public double px, pz, mx, mz;
		public int stage;
		public UUID id;
	}

	public static List<StormObject> storms() {
		List<StormObject> out = new ArrayList<StormObject>();
		if(ClientTickHandler.weatherManager == null) return out;
		for(FrontObject front : ClientTickHandler.weatherManager.getFronts()) {
			if(front == null) continue;
			for(WeatherObject wo : front.getWeatherObjects())
				if(wo instanceof StormObject && !wo.isDead) {
					out.add((StormObject) wo);
				}
		}
		return out;
	}

	public static List<StormSnap> snaps(BlockPos pos) {
		RadarScanner sc = RadarScanner.peek(pos);
		return sc == null ? Collections.<StormSnap>emptyList() : sc.snaps;
	}

	public static void render(TileRadar radar, double x, double y, double z, long scanId, double now) {
		RadarPpi.render(radar, x, y, z, RadarPpi.MODE_Z, now);
	}

	public static void drawSweep(TileRadar radar, double x, double y, double z, double now) {
		RadarPpi.sweep(radar, x, y, z, now);
	}

	public static int tornadoVariant(StormObject so) {
		return RadarShapes.tornadoVariant(so);
	}

	public static boolean largeHail(StormObject so) {
		return RadarShapes.largeHail(so);
	}

	public static String variantName(int variant) {
		return variant == 0 ? "rope" : variant == 2 ? "wedge" : "cone";
	}

	public static void reset() {
		RadarScanner.reset();
	}
}