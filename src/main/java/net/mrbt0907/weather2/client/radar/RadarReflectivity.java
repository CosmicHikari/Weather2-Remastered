package net.mrbt0907.weather2.client.radar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.lwjgl.opengl.GL11;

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
import net.mrbt0907.weather2.client.event.ClientTickHandler;
import net.mrbt0907.weather2.weather.storm.FrontObject;
import net.mrbt0907.weather2.weather.storm.StormObject;
import net.mrbt0907.weather2.weather.storm.WeatherObject;
import net.mrbt0907.weather2.util.Maths.Vec3;

// idk but it works and I'm sure it has more bugs than anything else
@SideOnly(Side.CLIENT)
public class RadarReflectivity {
	public static final int GRID = 96;
	public static final double HAIL_CORE_FRACTION = 0.45D;
	private static final Map<Long, RadarReflectivity> CACHE = new HashMap<Long, RadarReflectivity>();
	private static World lastWorld = null;
	private static final int[] SNOW_COL = {0xA8D8F0, 0x6FB6E0, 0x3D8FC4, 0xE8F4FF};
	private final float[] colors = new float[GRID * GRID * 4];
	private int displayList = -1;
	private long lastScan = -1L;
	private double lastUpdate = -100000.0D;
	private double lastUse = 0.0D;
	private float[] mesh = new float[0];
	private int meshVerts = 0;
	private static final double[] DBZ = {15.0D, 20.0D, 25.0D, 30.0D, 35.0D, 40.0D, 45.0D, 50.0D, 55.0D, 60.0D, 65.0D, 70.0D};
	private static final int[] COL = {8186748, 195842, 115969, 36352, 16644098, 15055872, 16618752, 16580608, 13893632, 12320768, 16253181, 9983174};
	public static List<StormObject> storms() {
		List<StormObject> out = new ArrayList<StormObject>();
		if(ClientTickHandler.weatherManager == null) return out;
		for(FrontObject front : ClientTickHandler.weatherManager.getFronts()) {
			for(WeatherObject wo : front.getWeatherObjects()) {
				if(wo instanceof StormObject && !wo.isDead) {
					out.add((StormObject) wo);
				}
			}
		}
		return out;
	}

	public static void render(TileRadar radar, double x, double y, double z, long scanId, double now) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.world == null) return;
		if(lastWorld != mc.world) {
			reset();
			lastWorld = mc.world;
		}

		long key = radar.getPos().toLong();
		RadarReflectivity grid = CACHE.get(key);
		if(grid == null) {
			grid = new RadarReflectivity();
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
			Iterator<Map.Entry<Long, RadarReflectivity>> it = CACHE.entrySet().iterator();
			while(it.hasNext()) {
				RadarReflectivity old = it.next().getValue();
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
		List<StormShape> shapes = new ArrayList<StormShape>();
		for (StormObject so : storms()) {
			if (!so.hasDownfall() && !so.isHailing())
				continue;
			double radius = Math.max(40.0D, so.size);
			if (Math.abs(so.pos.posX - centerX) > half + radius * 1.6D)
				continue;
			if (Math.abs(so.pos.posZ - centerZ) > half + radius * 1.6D)
				continue;
			shapes.add(makeShape(so, worldTime));
		}

		double cell = range / GRID;
		Vec3 sample = new Vec3(0.0D, 0.0D, 0.0D);
		for (int i = 0; i < GRID; i++) {
			for (int j = 0; j < GRID; j++) {
				double wx = centerX - half + (i + 0.5D) * cell;
				double wz = centerZ - half + (j + 0.5D) * cell;
				double dbz = 0.0D;
				boolean snow = false;
				for (int s = 0; s < shapes.size(); s++) {
					StormShape shape = shapes.get(s);
					if (wx < shape.minX || wx > shape.maxX || wz < shape.minZ || wz > shape.maxZ)
						continue;
					double value = dbzAt(shape, wx, wz, worldTime, sample);
					if (value > dbz) {
						dbz = value;
						snow = shape.storm.temperature <= 0.0F;
					}
				}
				toColor(dbz, colors, (i * GRID + j) * 4, snow);
			}
		}
	}

	private static StormShape makeShape(StormObject so, long worldTime) {
		StormShape shape = new StormShape();
		shape.storm = so;
		shape.radius = Math.max(40.0D, so.size);
		int stage = so.stage;
		int ef = Math.max(0, Math.min(5, stage - Stage.TORNADO.getStage()));

		shape.ef = ef;
		shape.tornadic = so.isTornado() && stage >= Stage.TORNADO.getStage();
		shape.cyclone = so.isCyclone() && stage >= Stage.TORNADO.getStage();
		shape.supercell = so.isTornado() && stage >= Stage.SEVERE.getStage();
		shape.hail = so.isHailing();
		if (shape.supercell)
			shape.peak = 52.0D + (shape.tornadic ? ef * 1.2D : 0.0D);
		else if (stage >= Stage.TORNADO.getStage())
			shape.peak = 56.0D + ef * 1.8D;
		else if (stage >= Stage.SEVERE.getStage())
			shape.peak = 50.0D;
		else if (stage >= Stage.THUNDER.getStage())
			shape.peak = 45.0D;
		else
			shape.peak = 30.0D + Math.min(8.0D, so.rain / 100.0D);
		double mx = so.motion.posX, mz = so.motion.posZ;
		double speed = Math.sqrt(mx * mx + mz * mz);
		if (speed < 1.0E-4D) {
			mx = 1.0D;
			mz = 0.3D;
			speed = Math.sqrt(mx * mx + mz * mz);
		}
		shape.fx = mx / speed;
		shape.fz = mz / speed;
		shape.stretch = 1.0D;
		shape.hookOutside = true;

		if (shape.supercell) {
			double turn = (rand(so, 4L).nextDouble() - 0.5D) * 0.9D + 0.12D * Math.sin(worldTime * 0.0015D + salt(so));
			double cos = Math.cos(turn), sin = Math.sin(turn);
			double nx = shape.fx * cos - shape.fz * sin;
			double nz = shape.fx * sin + shape.fz * cos;
			shape.fx = nx;
			shape.fz = nz;
			shape.stretch = 0.85D + rand(so, 5L).nextDouble() * 0.5D;
			shape.hookOutside = rand(so, 3L).nextBoolean();
		}

		if (shape.cyclone) {
			shape.eyeR = eyeRadius(so);
			shape.wallR = shape.eyeR + Math.max(25.0D, so.size * 0.15D);
		}

		if (shape.tornadic) {
			double offset = shape.hookOutside ? 0.35D : 0.12D;
			shape.cx = so.pos.posX + shape.fx * shape.radius * offset;
			shape.cz = so.pos.posZ + shape.fz * shape.radius * offset;
			int points = 48;
			shape.hookX = new double[points];
			shape.hookZ = new double[points];
			shape.hookW = new double[points];
			shape.hookDbz = new double[points];
			shape.hookMinX = Double.MAX_VALUE;
			shape.hookMaxX = -Double.MAX_VALUE;
			shape.hookMinZ = Double.MAX_VALUE;
			shape.hookMaxZ = -Double.MAX_VALUE;
			double hookRadius = shape.radius * (shape.hookOutside ? 0.36D : 0.3D);
			double baseAngle = Math.atan2(shape.fz, shape.fx);
			for (int i = 0; i < points; i++) {
				double t = (double) i / (points - 1);
				double angle = baseAngle - (1.0D - t) * Math.PI * 1.45D;
				double dist = hookRadius * (0.18D + 0.82D * t);
				shape.hookX[i] = so.pos.posX + Math.cos(angle) * dist;
				shape.hookZ[i] = so.pos.posZ + Math.sin(angle) * dist;
				shape.hookW[i] = Math.max(10.0D, shape.radius * (0.045D + 0.08D * t));
				shape.hookDbz[i] = shape.peak - 4.0D - 12.0D * (1.0D - t);
				double pad = shape.hookW[i] * 1.6D;
				shape.hookMinX = Math.min(shape.hookMinX, shape.hookX[i] - pad);
				shape.hookMaxX = Math.max(shape.hookMaxX, shape.hookX[i] + pad);
				shape.hookMinZ = Math.min(shape.hookMinZ, shape.hookZ[i] - pad);
				shape.hookMaxZ = Math.max(shape.hookMaxZ, shape.hookZ[i] + pad);
			}
		} else {
			shape.cx = so.pos.posX;
			shape.cz = so.pos.posZ;
		}
		shape.bounds();
		return shape;
	}

	private static double dbzAt(StormShape shape, double wx, double wz, long worldTime, Vec3 sample) {
		sample.posX = wx;
		sample.posZ = wz;
		float real = shape.storm.getDownfall(sample);
		if (real <= 0.0F && !shape.hail)
			return 0.0D;
		double seed = salt(shape.storm) * 17.13D;
		double drift = worldTime * 0.002D;
		double noiseA = fbm(wx / 70.0D + seed, wz / 70.0D - seed + drift);
		double noiseB = fbm(wx / 25.0D - seed * 0.7D + drift, wz / 25.0D + seed);
		double dbz = 0.0D;
		if (shape.cyclone) {
			double cdx = wx - shape.storm.pos.posX;
			double cdz = wz - shape.storm.pos.posZ;
			double dist = Math.sqrt(cdx * cdx + cdz * cdz);
			double norm = dist / (shape.radius * 1.4D);
			if (norm < 1.2D) {
				double angle = Math.atan2(cdz, cdx);
				double band = Math.cos(2.0D * angle + norm * 9.0D + noiseA);
				double value = shape.peak - 38.0D * norm + band * 10.0D + noiseB * 4.0D;
				if (shape.eyeR > 0.0D && dist < shape.eyeR) {
					double t = dist / shape.eyeR;
					value = 5.0D + (shape.peak - 5.0D) * Math.pow(t, 8.0D);
				} else if (dist < shape.wallR)
					value = shape.peak - 2.0D + noiseB * 3.0D;
				dbz = Math.max(dbz, value);
			}
			return gate(dbz, real);
		}
		double dx = wx - shape.cx;
		double dz = wz - shape.cz;
		double along = dx * shape.fx + dz * shape.fz;
		double cross = -dx * shape.fz + dz * shape.fx;
		double radiusAlong = shape.radius
				* (shape.tornadic ? (along >= 0.0D ? 1.15D : (shape.hookOutside ? 0.5D : 0.95D)) : 1.0D)
				* shape.stretch;
		double radiusCross = shape.radius * (shape.tornadic ? 0.75D : 0.9D) / Math.sqrt(shape.stretch);
		double norm = Math
				.sqrt((along / radiusAlong) * (along / radiusAlong) + (cross / radiusCross) * (cross / radiusCross));
		norm *= 1.0D + 0.28D * noiseA;

		if (norm < 1.3D) {
			double value = shape.peak - 40.0D * Math.pow(norm, 1.35D) + noiseB * 6.0D;
			if (shape.hail)
				value += 16.0D * Math.exp(-(norm / 0.75D) * (norm / 0.75D));
			if (shape.tornadic) {
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = shape.radius * 0.3D;
				if (coreDist < coreRadius)
					value -= 28.0D * (1.0D - coreDist / coreRadius);
			}
			dbz = Math.max(dbz, value);
		}

		if (shape.tornadic && shape.hookX != null && wx >= shape.hookMinX && wx <= shape.hookMaxX
				&& wz >= shape.hookMinZ && wz <= shape.hookMaxZ) {
			double best = 1.0E9D;
			int bestIndex = 0;
			for (int i = 0; i < shape.hookX.length; i++) {
				double hdx = wx - shape.hookX[i];
				double hdz = wz - shape.hookZ[i];
				double hNorm = Math.sqrt(hdx * hdx + hdz * hdz) / shape.hookW[i];
				if (hNorm < best) {
					best = hNorm;
					bestIndex = i;
				}
			}
			if (best < 1.6D)
				dbz = Math.max(dbz, shape.hookDbz[bestIndex] - 18.0D * best * best + noiseB * 4.0D);

			if (shape.ef >= 2) {
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = 6.0D + shape.radius * 0.035D;
				if (coreDist < coreRadius)
					dbz = Math.max(dbz, 64.0D + shape.ef * 1.5D - 10.0D * (coreDist / coreRadius));
			}
		}
		return gate(dbz, real);
	}

	private static double gate(double dbz, float real) {
		if (dbz <= 0.0D)
			return 0.0D;
		if (real <= 0.0F)
			return dbz * 0.35D;
		double realDbz = 10.0D * Math.log10(200.0D * Math.pow(Math.pow(real / 100.0D, 3.0D) * 0.2D, 1.6D) + 1.0D);
		return Math.max(dbz * 0.7D, Math.min(dbz, realDbz + 12.0D));
	}

	private static Random rand(StormObject so, long salt) {
		return new Random(so.getUUID().getMostSignificantBits() * 31L + so.getUUID().getLeastSignificantBits()
				+ salt * 0x9E3779B97F4A7C15L);
	}

	private static double salt(StormObject so) {
		return (so.getUUID().getLeastSignificantBits() & 0x7FFFFFFFL) % 1000L;
	}

	private static double eyeRadius(StormObject so) {
		int cat = Math.max(0, Math.min(5, so.stage - Stage.TORNADO.getStage()));
		double p = Math.max(0.0D, Math.min(1.0D, so.intensity - (so.stage - 1)));
		double open = cat < 3 ? 0.0D : cat == 3 ? 0.6D * p : cat == 4 ? 0.6D + 0.3D * p : 0.9D + 0.1D * p;
		return Math.max(30.0D, so.size * 0.18D) * open;
	}

	private static double hash(int x, int z) {
		int h = x * 374761393 + z * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		h ^= h >>> 16;
		return (h & 2147483647) / 2.147483647E9D * 2.0D - 1.0D;
	}

	private static double noise(double x, double z) {
		int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
		double fx = x - ix, fz = z - iz;
		double sx = fx * fx * (3.0D - 2.0D * fx);
		double sz = fz * fz * (3.0D - 2.0D * fz);
		return (hash(ix, iz) * (1.0D - sx) + hash(ix + 1, iz) * sx) * (1.0D - sz)
				+ (hash(ix, iz + 1) * (1.0D - sx) + hash(ix + 1, iz + 1) * sx) * sz;
	}

	private static double fbm(double x, double z) {
		return noise(x, z) * 0.6D + noise(x * 2.1D + 5.3D, z * 2.1D - 1.7D) * 0.3D
				+ noise(x * 4.3D - 2.2D, z * 4.3D + 7.1D) * 0.1D;
	}

	private static class StormShape {
		StormObject storm;
		double cx, cz, radius, peak, fx, fz;
		double stretch = 1.0D;
		double eyeR, wallR;
		boolean tornadic, cyclone, supercell, hookOutside, hail;
		int ef;
		double minX, maxX, minZ, maxZ;
		double hookMinX, hookMaxX, hookMinZ, hookMaxZ;
		double[] hookX, hookZ, hookW, hookDbz;

		void bounds() {
			double pad = radius * 2.5D;
			minX = cx - pad;
			maxX = cx + pad;
			minZ = cz - pad;
			maxZ = cz + pad;
		}
	}

	private static double toDbz(float rain, float hail) {
		double z = 0.0D;
		if (rain > 0.0F) {
			double rate = Math.pow(rain / 100.0D, 3.0D) * 0.2D;
			if (rate > 0.0D)
				z += 200.0D * Math.pow(rate, 1.6D);
		}
		if (hail > 100.0F) {
			double dbzHail = Math.min(70.0D, 45.0D + (hail - 100.0D) * 0.15D);
			z += Math.pow(10.0D, dbzHail / 10.0D);
		}
		return z <= 0.0D ? 0.0D : 10.0D * Math.log10(z);
	}

	private static void toColor(double dbz, float[] out, int index, boolean snow) {
		if (dbz < DBZ[0]) {
			out[index + 3] = 0.0F;
			return;
		}
		int color;
		if (snow) {
			color = SNOW_COL[dbz >= 45.0D ? 3 : dbz >= 35.0D ? 2 : dbz >= 25.0D ? 1 : 0];
		} else {
			color = COL[COL.length - 1];
			for (int i = DBZ.length - 1; i >= 0; i--) {
				if (dbz >= DBZ[i]) {
					color = COL[i];
					break;
				}
			}
		}
		out[index] = (color >> 16 & 0xFF) / 255.0F;
		out[index + 1] = (color >> 8 & 0xFF) / 255.0F;
		out[index + 2] = (color & 0xFF) / 255.0F;
		out[index + 3] = dbz < 20.0D ? 0.55F : 0.85F;
	}

	private static double dbzAt(Shape shape, double wx, double wz, long worldTime) {
		if (shape.cloud) {
			double dx = wx - shape.cx;
			double dz = wz - shape.cz;
			double norm = Math.sqrt(dx * dx + dz * dz) / shape.radius;
			return norm >= 1.0D ? 0.0D : shape.peak - 3.0D * norm * norm;
		}

		double seed = salt(shape.storm) * 17.13D;
		double drift = worldTime * 0.002D;
		double noiseA = fbm(wx / 70.0D + seed, wz / 70.0D - seed + drift);
		double noiseB = fbm(wx / 25.0D - seed * 0.7D + drift, wz / 25.0D + seed);
		double dbz = 0.0D;

		if (shape.cyclone) {
			double cdx = wx - shape.storm.pos.posX;
			double cdz = wz - shape.storm.pos.posZ;
			double dist = Math.sqrt(cdx * cdx + cdz * cdz);
			double norm = dist / (shape.radius * 1.4D);
			if (norm < 1.2D) {
				double angle = Math.atan2(cdz, cdx);
				double band = Math.cos(2.0D * angle + norm * 9.0D + noiseA);
				double value = shape.peak - 38.0D * norm + band * 10.0D + noiseB * 4.0D;
				if (shape.eyeR > 0.0D && dist < shape.eyeR) {
					double t = dist / shape.eyeR;
					value = 5.0D + (shape.peak - 5.0D) * Math.pow(t, 8.0D);
				} else if (dist < shape.wallR)
					value = shape.peak - 2.0D + noiseB * 3.0D;
				dbz = Math.max(dbz, value);
			}
			return dbz;
		}

		double dx = wx - shape.cx;
		double dz = wz - shape.cz;
		double along = dx * shape.fx + dz * shape.fz;
		double cross = -dx * shape.fz + dz * shape.fx;
		double radiusAlong = shape.radius
				* (shape.tornadic ? (along >= 0.0D ? 1.15D : (shape.hookOutside ? 0.5D : 0.95D)) : 1.0D)
				* shape.stretch;
		double radiusCross = shape.radius * (shape.tornadic ? 0.75D : 0.9D) / Math.sqrt(shape.stretch);
		double norm = Math
				.sqrt((along / radiusAlong) * (along / radiusAlong) + (cross / radiusCross) * (cross / radiusCross));
		norm *= 1.0D + 0.28D * noiseA;

		if (norm < 1.3D) {
			double value = shape.peak - 40.0D * Math.pow(norm, 1.35D) + noiseB * 6.0D;
			if (shape.hail)
				value += 16.0D * Math.exp(-(norm / 0.75D) * (norm / 0.75D));
			if (shape.tornadic) {
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = shape.radius * 0.3D;
				if (coreDist < coreRadius)
					value -= 28.0D * (1.0D - coreDist / coreRadius);
			}
			dbz = Math.max(dbz, value);
		}

		if (shape.tornadic && shape.hookX != null && wx >= shape.hookMinX && wx <= shape.hookMaxX
				&& wz >= shape.hookMinZ && wz <= shape.hookMaxZ) {
			double best = 1.0E9D;
			int bestIndex = 0;
			for (int i = 0; i < shape.hookX.length; i++) {
				double hdx = wx - shape.hookX[i];
				double hdz = wz - shape.hookZ[i];
				double hNorm = Math.sqrt(hdx * hdx + hdz * hdz) / shape.hookW[i];
				if (hNorm < best) {
					best = hNorm;
					bestIndex = i;
				}
			}
			if (best < 1.6D)
				dbz = Math.max(dbz, shape.hookDbz[bestIndex] - 18.0D * best * best + noiseB * 4.0D);

			if (shape.ef >= 2) {
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = 6.0D + shape.radius * 0.035D;
				if (coreDist < coreRadius)
					dbz = Math.max(dbz, 64.0D + shape.ef * 1.5D - 10.0D * (coreDist / coreRadius));
			}
		}
		return dbz;
	}

	private static void toColor(double dbz, float[] out, int index) {
		if (dbz < DBZ[0]) {
			out[index + 3] = 0.0F;
			return;
		}
		int color = COL[COL.length - 1];
		for (int i = DBZ.length - 1; i >= 0; i--) {
			if (dbz >= DBZ[i]) {
				color = COL[i];
				break;
			}
		}
		out[index] = (color >> 16 & 0xFF) / 255.0F;
		out[index + 1] = (color >> 8 & 0xFF) / 255.0F;
		out[index + 2] = (color & 0xFF) / 255.0F;
		out[index + 3] = dbz < 20.0D ? 0.55F : 0.85F;
	}

	private void buildMesh() {
		int cells = 0;
		for (int i = 0; i < GRID * GRID; i++)
			if (colors[i * 4 + 3] > 0.0F)
				cells++;

		int floats = cells * 4 * 7;
		if (mesh.length < floats)
			mesh = new float[floats];

		int p = 0;
		float step = 1.0F / GRID;
		for (int i = 0; i < GRID; i++) {
			for (int j = 0; j < GRID; j++) {
				int c = (i * GRID + j) * 4;
				float a = colors[c + 3];
				if (a <= 0.0F)
					continue;
				float r = colors[c], g = colors[c + 1], b = colors[c + 2];
				float x0 = -0.5F + i * step, z0 = -0.5F + j * step;
				float x1 = x0 + step, z1 = z0 + step;
				p = vert(p, x0, z0, r, g, b, a);
				p = vert(p, x0, z1, r, g, b, a);
				p = vert(p, x1, z1, r, g, b, a);
				p = vert(p, x1, z0, r, g, b, a);
			}
		}
		meshVerts = cells * 4;
	}

	public static void drawSweep(TileRadar radar, double x, double y, double z, double now) {
		double half = radar.renderRange - 0.5D;
		double period = Math.max(1, radar.pingRate);
		double angle = (now % period) / period * Math.PI * 2.0D - Math.PI / 2.0D;
		int segments = 14;
		double trail = Math.toRadians(45.0D);
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x + 0.5F, (float) y + 1.112F, (float) z + 0.5F);
		GlStateManager.disableLighting();
		GlStateManager.disableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		GlStateManager.disableCull();
		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buf = tess.getBuffer();
		buf.begin(4, DefaultVertexFormats.POSITION_COLOR);
		for (int i = 0; i < segments; i++) {
			double a0 = angle - trail * i / segments;
			double a1 = angle - trail * (i + 1) / segments;
			float al0 = 0.45F * (1.0F - (float) i / segments);
			float al1 = 0.45F * (1.0F - (float) (i + 1) / segments);
			buf.pos(0.0D, 0.0D, 0.0D).color(0.35F, 1.0F, 0.95F, al0).endVertex();
			buf.pos(Math.cos(a0) * half, 0.0D, Math.sin(a0) * half).color(0.35F, 1.0F, 0.95F, al0).endVertex();
			buf.pos(Math.cos(a1) * half, 0.0D, Math.sin(a1) * half).color(0.35F, 1.0F, 0.95F, al1).endVertex();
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
		if (meshVerts == 0)
			return;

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
		for (int i = 0; i < meshVerts; i++) {
			int p = i * 7;
			buf.pos(mesh[p], mesh[p + 1], mesh[p + 2]).color(mesh[p + 3], mesh[p + 4], mesh[p + 5], mesh[p + 6])
					.endVertex();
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
	}

	public static void reset() {
		for (RadarReflectivity grid : CACHE.values())
			grid.deleteList();
		CACHE.clear();
	}

	private static class Shape {
		StormObject storm;
		double cx, cz, radius, peak, fx, fz;
		double stretch = 1.0D;
		double eyeR, wallR;
		boolean tornadic, cyclone, supercell, hookOutside, hail, cloud;
		int ef;
		double minX, maxX, minZ, maxZ;
		double hookMinX, hookMaxX, hookMinZ, hookMaxZ;
		double[] hookX, hookZ, hookW, hookDbz;

		void bounds() {
			double pad = radius * 2.5D;
			minX = cx - pad;
			maxX = cx + pad;
			minZ = cz - pad;
			maxZ = cz + pad;
		}
	}
}