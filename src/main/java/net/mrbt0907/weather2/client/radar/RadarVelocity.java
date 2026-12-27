package net.mrbt0907.weather2.client.radar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.client.radar.physics.RadarPpi;
import net.mrbt0907.weather2.client.radar.physics.RadarScanner;
import net.mrbt0907.weather2.client.radar.physics.RadarVolume;
import net.mrbt0907.weather2.weather.storm.StormObject;

// It's almost a copy and paste of RadarReflectivity it probably has some bugs check it out
@SideOnly(Side.CLIENT)
public class RadarVelocity {
	public static class Marker {
		public double wx, wz, shear;
		public boolean tornadic;
		public int variant;
	}

	public static void render(TileRadar radar, double x, double y, double z, long scanId, double now) {
		RadarPpi.render(radar, x, y, z, RadarPpi.MODE_V, now);
	}

	/**
	 * Azimuthal shear measured over the volume
	 */
	public static List<Marker> markers(BlockPos pos) {
		RadarScanner sc = RadarScanner.peek(pos);
		if (sc == null)
			return Collections.<Marker>emptyList();
		RadarVolume v = sc.vol;
		List<Marker> out = new ArrayList<Marker>();
		List<StormObject> storms = null;
		int win = 4;

		for (int g = 4; g < v.gates; g += 2) {
			double r = (g + 0.5D) * v.gateLen;
			for (int i = 0; i < v.rays; i += 2) {
				double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
				int hits = 0;
				for (int k = -win; k <= win; k++) {
					int idx = v.idx((i + k + v.rays) % v.rays, g);
					if ((v.flags[idx] & RadarVolume.HASV) == 0)
						continue;
					if (v.z[idx] != RadarVolume.NONE && v.z[idx] < 20.0F)
						continue;
					double val = v.v[idx];
					if (val < min)
						min = val;
					if (val > max)
						max = val;
					hits++;
				}
				if (hits < 6)
					continue;
				double shear = max - min;
				if (shear < 25.0D)
					continue;
				double arc = r * Math.toRadians(win * 2.0D * 360.0D / v.rays);
				boolean tvs = shear >= 40.0D && arc <= 600.0D;
				if (!tvs && arc > 1500.0D)
					continue;

				double phi = Math.toRadians(i * 360.0D / v.rays);
				double wx = pos.getX() + 0.5D + Math.sin(phi) * r;
				double wz = pos.getZ() + 0.5D - Math.cos(phi) * r;
				boolean dup = false;
				for (Marker m : out)
					if (Math.abs(m.wx - wx) < 80.0D && Math.abs(m.wz - wz) < 80.0D) {
						dup = true;
						break;
					}
				if (dup)
					continue;

				if (storms == null)
					storms = RadarReflectivity.storms();
				Marker m = new Marker();
				m.wx = wx;
				m.wz = wz;
				m.shear = shear;
				m.tornadic = tvs;
				m.variant = variantAt(storms, wx, wz);
				out.add(m);
				if (out.size() >= 8)
					return out;
			}
		}
		return out;
	}

	private static int variantAt(List<StormObject> storms, double wx, double wz) {
		StormObject best = null;
		double bestDist = Double.MAX_VALUE;
		for (StormObject so : storms) {
			double dx = so.pos.posX - wx, dz = so.pos.posZ - wz;
			double d = dx * dx + dz * dz;
			if (d < bestDist) {
				bestDist = d;
				best = so;
			}
		}
		return best == null ? 1 : RadarReflectivity.tornadoVariant(best);
	}

	public static void reset() {
		RadarScanner.reset();
	}
}