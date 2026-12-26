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

/**
 * Dual-polarization correlation coefficient. It is high when the scatterers are uniform and low when they are not
 * or at least that is my understanding of these radars
*/
@SideOnly(Side.CLIENT)
public class RadarCorrelation {
	public static final int GRID = ConfigMisc.radar_grid_resolution;
	private static final Map<Long, RadarCorrelation> CACHE = new HashMap<Long, RadarCorrelation>();
	private static World lastWorld = null;
	private final float[] colors = new float[GRID * GRID * 4];
	private final List<Marker> marks = new ArrayList<Marker>();
	private float[] mesh = new float[0];
	private int meshVerts = 0;
	private long lastScan = -1L;
	private double lastUpdate = -100000.0D;
	private double lastUse = 0.0D;
	private static final double[] CC = {0.20D, 0.35D, 0.50D, 0.60D, 0.70D, 0.80D, 0.85D, 0.90D, 0.93D, 0.96D, 0.98D};
	private static final int[] COL = {0x404040, 0x2050A0, 0x3080D0, 0x40C0E0, 0x30C060, 0xA0D040, 0xE0D020, 0xF09020, 0xE04020, 0xE06080, 0xC02060};
	public static class Marker {
		public double wx, wz, cc;
	}

	public static List<Marker> markers(BlockPos pos) {
		RadarCorrelation grid = CACHE.get(pos.toLong());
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
		RadarCorrelation grid = CACHE.get(key);
		if(grid == null) {
			grid = new RadarCorrelation();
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
			Iterator<Map.Entry<Long, RadarCorrelation>> it = CACHE.entrySet().iterator();
			while(it.hasNext()) {
				RadarCorrelation old = it.next().getValue();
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
			if(!so.hasDownfall() && !so.isHailing() && so.flyingBlocks <= 0) continue;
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
                double best = 0.0D;
                double cc = 1.0D;
                boolean has = false;
                for(int s = 0; s < active.size(); s++) {
                    StormObject so = active.get(s);
                    double dx = wx - so.pos.posX;
                    double dz = wz - so.pos.posZ;
                    double r = Math.sqrt(dx * dx + dz * dz);
                    if(r > so.size * 1.3D) continue;
                    sample.posX = wx;
                    sample.posZ = wz;
                    float echo = so.getDownfall(sample);
                    double debris = debrisAt(so, wx, wz);
                    if(echo <= 0.0F && debris <= 0.0D) continue;
                    double weight = echo + debris * 200.0D;
                    if(weight <= best) continue;
                    best = weight;
                    has = true;
                    // rainfall patterns correlate almost perfectly, snowfall patterns correlate somewhat less.
                    double value = so.temperature <= 0.0F ? 0.965D : 0.985D;
                    if(so.isHailing()) {
                        boolean large = RadarReflectivity.largeHail(so);
                        double core = so.size * (large ? 0.55D : 0.40D);
                        double f = core <= 0.0D ? 0.0D : Math.max(0.0D, 1.0D - r / core);
                        double amount = Math.max(0.0D, Math.min(1.0D, (so.hail - 100.0D) / 150.0D));
                        value -= f * ((large ? 0.14D : 0.06D) + 0.08D * amount);
                    }
                    if(debris > 0.0D) value -= 0.42D * debris;
                    value += 0.012D * fbm(wx / 55.0D, wz / 55.0D + drift);
                    cc = Math.max(0.20D, Math.min(1.0D, value));
                }
                if(!has) {
                    colors[index + 3] = 0.0F;
                    continue;
                }
                toColor(cc, colors, index);
            }
        }
		findDebris(active);
	}

	/**particle ejected into the air have an irregular shape, which eliminates the correlation between the 2 polarizations.*/
	private static double debrisAt(StormObject so, double wx, double wz) {
		if(!so.isTornado() || so.stage < Stage.TORNADO.getStage() || so.flyingBlocks <= 0) return 0.0D;
		double dx = wx - so.posGround.posX;
		double dz = wz - so.posGround.posZ;
		double d = Math.sqrt(dx * dx + dz * dz);
		double radius = Math.max(25.0D, so.funnelSize * 0.8D);
		if(d >= radius) return 0.0D;
		double load = Math.min(1.0D, so.flyingBlocks / 40.0D);
		return load * (1.0D - d / radius);
	}

	private void findDebris(List<StormObject> active) {
		for(int s = 0; s < active.size(); s++) {
			StormObject so = active.get(s);
			if(!so.isTornado() || so.stage < Stage.TORNADO.getStage() || so.flyingBlocks < 20) continue;
			Marker mark = new Marker();
			mark.wx = so.posGround.posX;
			mark.wz = so.posGround.posZ;
			mark.cc = Math.max(0.20D, 0.985D - 0.42D * Math.min(1.0D, so.flyingBlocks / 40.0D));
			marks.add(mark);
		}
	}

	private static void toColor(double cc, float[] out, int index) {
		int band = 0;
		for(int i = CC.length - 1; i >= 0; i--) {
			if(cc >= CC[i]) {
				band = i;
				break;
			}
		}
		int color = COL[band];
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
		if(mesh.length < floats) mesh = new float[floats];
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
		for(RadarCorrelation grid : CACHE.values()) {
            grid.deleteList();
        }
		CACHE.clear();
	}
}