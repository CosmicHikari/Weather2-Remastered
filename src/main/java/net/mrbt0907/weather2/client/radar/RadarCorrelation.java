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

@SideOnly(Side.CLIENT)
public class RadarCorrelation {
	public static class Marker {
		public double wx, wz, cc;
	}

	public static void render(TileRadar radar, double x, double y, double z, long scanId, double now) {
		RadarPpi.render(radar, x, y, z, RadarPpi.MODE_RHO, now);
	}

	public static List<Marker> markers(BlockPos pos) {
		RadarScanner sc = RadarScanner.peek(pos);
		if(sc == null) return Collections.<Marker>emptyList();
		RadarVolume v = sc.vol;
		List<Marker> out = new ArrayList<Marker>();
		for (int g = 2; g < v.gates; g++) {
			double r = (g + 0.5D) * v.gateLen;
			for(int i = 0; i < v.rays; i++) {
				int idx = v.idx(i, g);
				if(v.z[idx] == RadarVolume.NONE || v.z[idx] < 35.0F) continue;
				if(v.rho[idx] <= 0.0F || v.rho[idx] > 0.80F) continue;

				double phi = Math.toRadians(i * 360.0D / v.rays);
				double wx = pos.getX() + 0.5D + Math.sin(phi) * r;
				double wz = pos.getZ() + 0.5D - Math.cos(phi) * r;
				boolean dup = false;
				for(Marker m : out)
					if(Math.abs(m.wx - wx) < 100.0D && Math.abs(m.wz - wz) < 100.0D) {
						dup = true;
						break;
					}
				if(dup) continue;

				Marker m = new Marker();
				m.wx = wx;
				m.wz = wz;
				m.cc = v.rho[idx];
				out.add(m);
				if (out.size() >= 4) return out;
			}
		}
		return out;
	}

	public static void reset() {
		RadarScanner.reset();
	}
}