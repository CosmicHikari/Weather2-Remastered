package net.mrbt0907.weather2.client.radar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.api.weather.WeatherEnum.Stage;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.config.ConfigMisc;
import net.mrbt0907.weather2.util.Maths.Vec3;
import net.mrbt0907.weather2.weather.storm.StormObject;

// It's almost a copy and paste of RadarReflectivity it probably has some bugs check it out
@SideOnly(Side.CLIENT)
public class RadarVelocity {
	public static final int GRID = ConfigMisc.radar_grid_resolution;
	private static final Map<Long, RadarVelocity> CACHE = new HashMap<Long, RadarVelocity>();
	private static World lastWorld = null;
	// m/s symmetric negative value indicate the direction toward the radar positive
	// value indicate the opposite direction
	private static final double[] VEL = {1.5D, 4.0D, 7.0D, 11.0D, 15.0D, 20.0D, 26.0D, 33.0D};
	private static final int[] IN = {0x9FE89F, 0x5FD85F, 0x20C020, 0x00A000, 0x008000, 0x00D8D8, 0x0090FF, 0xE0FFFF};
	private static final int[] OUT = {0xE89F9F, 0xD85F5F, 0xC02020, 0xA00000, 0x800000, 0xD84000, 0xFF9000, 0xFFFF00};
	private static final double[] EF_MPH = {65.0D, 92.0D, 119.0D, 146.0D, 173.0D, 200.0D};
	private static final double[] SS_MPH = {74.0D, 96.0D, 111.0D, 130.0D, 155.0D};
	private static final double MPH_TO_MS = 0.44704D;
	private final float[] colors = new float[GRID * GRID * 4];
	private final List<Marker> marks = new ArrayList<Marker>();
	private float[] mesh = new float[0];
	private int meshVerts = 0;
	private long lastScan = -1L;
	private double lastUpdate = -100000.0D;
	private double lastUse = 0.0D;
	public static class Marker {
		public double wx, wz, shear;
		public boolean tornadic;
		public int variant;
	}

	public static List<Marker> markers(BlockPos pos) {
		RadarVelocity grid = CACHE.get(pos.toLong());
		return grid == null ? Collections.<Marker>emptyList() : grid.marks;
	}

	public static void render(TileRadar radar, double x, double y, double z, long scanId, double now) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.world == null) return;
		if(lastWorld != mc.world) {
			reset();
			lastWorld = mc.world;
		}
		long key = radar.getPos().toLong();
		RadarVelocity grid = CACHE.get(key);
		if(grid == null) {
			grid = new RadarVelocity();
			CACHE.put(key, grid);
		}
		grid.lastUse = now;
		boolean recompute = scanId != grid.lastScan;
		if(!recompute && radar.liveRadar) {
			recompute = now - grid.lastUpdate >= 20.0D || now < grid.lastUpdate;
		}

		if(recompute) {
			grid.lastScan = scanId;
			grid.lastUpdate = now;
			grid.compute(radar, mc.world.getTotalWorldTime());
			grid.buildMesh();
		}

		grid.draw(x, y, z, (radar.renderRange - 0.5F) * 2.0F);

		if(CACHE.size() > 64) {
			Iterator<Map.Entry<Long, RadarVelocity>> it = CACHE.entrySet().iterator();
			while(it.hasNext()) {
				RadarVelocity old = it.next().getValue();
				if(now - old.lastUse > 1200.0D || now < old.lastUse) {
					old.deleteList();
					it.remove();
				}
			}
		}
	}

	private void compute(TileRadar radar, long worldTime) {
		BlockPos pos = radar.getPos();
		double range = Math.max(64.0D, radar.pingRange);
		double half = range / 2.0D;
		double centerX = pos.getX() + 0.5D;
		double centerZ = pos.getZ() + 0.5D;
		List<StormObject> active = new ArrayList<StormObject>();
		for(StormObject so : RadarReflectivity.storms()) {
			if(!so.hasDownfall() && !so.isHailing()) continue;
			if(Math.abs(so.pos.posX - centerX) > half + so.size * 1.4D) continue;
			if(Math.abs(so.pos.posZ - centerZ) > half + so.size * 1.4D) continue;
			active.add(so);
		}

		marks.clear();
		double cell = range / GRID;
		double drift = worldTime * 0.002D;
		Vec3 sample = new Vec3(0.0D, 0.0D, 0.0D);
		for(int i = 0; i < GRID; i++) {
			for(int j = 0; j < GRID; j++) {
				int index = (i * GRID + j) * 4;
				double wx = centerX - half + (i + 0.5D) * cell;
				double wz = centerZ - half + (j + 0.5D) * cell;
				double rx = wx - centerX;
				double rz = wz - centerZ;
				double rd = Math.sqrt(rx * rx + rz * rz);
				if(rd < 1.0D) {
					colors[index + 3] = 0.0F;
					continue;
				}
				double ux = rx / rd;
				double uz = rz / rd;
				double best = 0.0D;
				double vx = 0.0D, vz = 0.0D;
				boolean has = false;
				for(int s = 0; s < active.size(); s++) {
					StormObject so = active.get(s);
					double dx = wx - so.pos.posX;
					double dz = wz - so.pos.posZ;
					double r = Math.sqrt(dx * dx + dz * dz);
					if(r > so.size * 1.3D) {
						continue;
					}
					
					sample.posX = wx;
					sample.posZ = wz;
					float echo = so.getDownfall(sample);
					if(echo <= 0.0F && !so.isHailing()) {
						continue;
					}
					double weight = echo + (so.isHailing() ? 100.0F : 0.0F);
					if(weight <= best) continue;
					best = weight;
					has = true;
					double tx = so.motion.posX * 20.0D;
					double tz = so.motion.posZ * 20.0D;
					double peak = peakWind(so);
					double core = coreRadius(so);
					double rr = Math.max(r, 0.001D);
					double vt = r < core ? peak * (r / core) : peak * Math.pow(core / rr, 0.6D);
					double tanX = -dz / rr;
					double tanZ = dx / rr;
					vx = tx + tanX * vt;
					vz = tz + tanZ * vt;
				}

				if(!has) {
					colors[index + 3] = 0.0F;
					continue;
				}
				double radial = vx * ux + vz * uz;
				radial += 1.2D * fbm(wx / 45.0D, wz / 45.0D + drift);
				toColor(radial, colors, index);
			}
		}
		findCouplets(active, centerX, centerZ);
	}

	private void findCouplets(List<StormObject> active, double centerX, double centerZ) {
		for(int s = 0; s < active.size(); s++) {
			StormObject so = active.get(s);
			if(so.stage < Stage.SEVERE.getStage()) continue;
			double core = coreRadius(so);
			double peak = peakWind(so);
			double min = Double.MAX_VALUE;
			double max = -Double.MAX_VALUE;
			for(int k = 0; k < 16; k++) {
				double a = k * Math.PI * 2.0D / 16.0D;
				double ox = Math.cos(a) * core;
				double oz = Math.sin(a) * core;
				double rx = so.pos.posX + ox - centerX;
				double rz = so.pos.posZ + oz - centerZ;
				double rd = Math.sqrt(rx * rx + rz * rz);
				if(rd < 1.0D) continue;
				double vx = so.motion.posX * 20.0D + (-oz / core) * peak;
				double vz = so.motion.posZ * 20.0D + (ox / core) * peak;
				double radial = (vx * rx + vz * rz) / rd;
				if(radial < min) {
					min = radial;
				}
				if(radial > max) {
					max = radial;
				}
			}
			if(min == Double.MAX_VALUE) continue;
			double shear = max - min;
			if(shear < 25.0D) continue;
			Marker mark = new Marker();
			mark.wx = so.pos.posX;
			mark.wz = so.pos.posZ;
			mark.shear = shear;
			mark.tornadic = so.stage >= Stage.TORNADO.getStage() && shear >= 40.0D;
			mark.variant = RadarReflectivity.tornadoVariant(so);
			marks.add(mark);
		}
	}

	private static double peakWind(StormObject so) {
		if(so.stage >= Stage.TORNADO.getStage()) {
			int idx = Math.max(0, Math.min(5, so.stage - Stage.TORNADO.getStage()));
			double mph = so.isCyclone() ? SS_MPH[Math.min(idx, 4)] : EF_MPH[idx];
			return mph * MPH_TO_MS;
		}
		if(so.stage >= Stage.SEVERE.getStage()) return 40.0D * MPH_TO_MS;
		if(so.stage >= Stage.THUNDER.getStage()) return 25.0D * MPH_TO_MS;
		return 12.0D * MPH_TO_MS;
	}

	private static double coreRadius(StormObject so) {
		if(so.stage >= Stage.TORNADO.getStage()) {
			return Math.max(8.0D, so.funnelSize * 0.5D);
		}
		return Math.max(20.0D, so.size * 0.25D);
	}

	private static void toColor(double radial, float[] out, int index) {
		double a = Math.abs(radial);
		if(a < VEL[0]) {
			out[index] = 0.45F;
			out[index + 1] = 0.45F;
			out[index + 2] = 0.45F;
			out[index + 3] = 0.35F;
			return;
		}
		int band = VEL.length - 1;
		for(int i = VEL.length - 1; i >= 0; i--) {
			if(a >= VEL[i]) {
				band = i;
				break;
			}
		}
		int color = radial < 0.0D ? IN[band] : OUT[band];
		out[index] = (color >> 16 & 0xFF) / 255.0F;
		out[index + 1] = (color >> 8 & 0xFF) / 255.0F;
		out[index + 2] = (color & 0xFF) / 255.0F;
		out[index + 3] = 0.85F;
	}

	private static double hash(int x, int z) {
		int h = x * 374761393 + z * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		h ^= h >>> 16;
		return (h & 2147483647) / 2.147483647E9D * 2.0D - 1.0D;
	}

	private static double noise(double x, double z) {
		int ix = (int) Math.floor(x);
		int iz = (int) Math.floor(z);
		double fx = x - ix;
		double fz = z - iz;
		double sx = fx * fx * (3.0D - 2.0D * fx);
		double sz = fz * fz * (3.0D - 2.0D * fz);
		return (hash(ix, iz) * (1.0D - sx) + hash(ix + 1, iz) * sx) * (1.0D - sz) + (hash(ix, iz + 1) * (1.0D - sx) + hash(ix + 1, iz + 1) * sx) * sz;
	}

	private static double fbm(double x, double z) {
		return noise(x, z) * 0.6D + noise(x * 2.1D + 5.3D, z * 2.1D - 1.7D) * 0.3D + noise(x * 4.3D - 2.2D, z * 4.3D + 7.1D) * 0.1D;
	}

	private void buildMesh() {
		int cells = 0;
		for(int i = 0; i < GRID * GRID; i++) {
			if(colors[i * 4 + 3] > 0.0F) {
				cells++;
			}
		}
		int floats = cells * 4 * 7;
		if(mesh.length < floats) {
			mesh = new float[floats];
		}
		int p = 0;
		float step = 1.0F / GRID;
		for(int i = 0; i < GRID; i++) {
			for(int j = 0; j < GRID; j++) {
				int c = (i * GRID + j) * 4;
				float a = colors[c + 3];
				if(a <= 0.0F) continue;
				float r = colors[c];
				float g = colors[c + 1];
				float b = colors[c + 2];
				float x0 = -0.5F + i * step;
				float z0 = -0.5F + j * step;
				float x1 = x0 + step;
				float z1 = z0 + step;
				p = vert(p, x0, z0, r, g, b, a);
				p = vert(p, x0, z1, r, g, b, a);
				p = vert(p, x1, z1, r, g, b, a);
				p = vert(p, x1, z0, r, g, b, a);
			}
		}
		meshVerts = cells * 4;
	}

	private int vert(int p, float x, float z, float r, float g, float b, float a) {
		mesh[p++] = x;
		mesh[p++] = 0.0F;
		mesh[p++] = z;
		mesh[p++] = r;
		mesh[p++] = g;
		mesh[p++] = b;
		mesh[p++] = a;
		return p;
	}

	private void draw(double x, double y, double z, float plate) {
		if(meshVerts == 0) return;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x + 0.5F, (float) y + 1.105F, (float) z + 0.5F);
		GlStateManager.scale(plate, 1.0F, plate);
		GlStateManager.disableLighting();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		GlStateManager.disableTexture2D();
		GlStateManager.disableCull();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buf = tess.getBuffer();

		buf.begin(7, DefaultVertexFormats.POSITION_COLOR);
		for(int i = 0; i < meshVerts; i++) {
			int p = i * 7;
			buf.pos(mesh[p], mesh[p + 1], mesh[p + 2]).color(mesh[p + 3], mesh[p + 4], mesh[p + 5], mesh[p + 6]).endVertex();
		}
		tess.draw();
		GlStateManager.enableCull();
		GlStateManager.depthMask(true);
		GlStateManager.enableTexture2D();
		GlStateManager.enableLighting();
		GlStateManager.disableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
	}

	private void deleteList() {
		mesh = new float[0];
		meshVerts = 0;
		marks.clear();
	}

	public static void reset() {
		for(RadarVelocity grid : CACHE.values()) {
			grid.deleteList();
		}
		CACHE.clear();
	}
}