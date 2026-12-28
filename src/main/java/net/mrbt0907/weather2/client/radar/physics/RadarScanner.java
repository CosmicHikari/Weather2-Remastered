package net.mrbt0907.weather2.client.radar.physics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.mrbt0907.weather2.api.weather.WeatherEnum.Stage;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.client.event.ClientTickHandler;
import net.mrbt0907.weather2.client.radar.RadarReflectivity;
import net.mrbt0907.weather2.client.weather.WeatherManagerClient;
import net.mrbt0907.weather2.config.ConfigMisc;
import net.mrbt0907.weather2.util.WeatherUtilBlock;
import net.mrbt0907.weather2.weather.storm.FrontObject;
import net.mrbt0907.weather2.weather.storm.StormObject;
import net.mrbt0907.weather2.weather.storm.WeatherObject;

public final class RadarScanner {
	public static final int RAYS = 180;
	private static final Map<Long, RadarScanner> CACHE = new HashMap<Long, RadarScanner>();
	private static World lastWorld;
	public final RadarVolume vol;
	public final List<RadarReflectivity.StormSnap> snaps = new ArrayList<RadarReflectivity.StormSnap>();
	public double azimuth;
	public float[] mesh = new float[0];
	public int meshVerts;
	public int meshMode = -1;
	public boolean meshDirty = true;
	private final RadarShapes.Shape[] shapes = new RadarShapes.Shape[64];
	private final RadarShapes.Out out = new RadarShapes.Out();
	private final Map<Long, Integer> heights = new HashMap<Long, Integer>();
	private int shapeCount;
	private double rayAcc;
	private int rayCursor;
	private long lastTick = -1L;
	private long lastUse;
	private RadarScanner(int gates) {
		vol = new RadarVolume(RAYS, gates);
	}
	public static RadarScanner get(TileRadar radar) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.world == null) return null;
		if(lastWorld != mc.world) {
			CACHE.clear();
			lastWorld = mc.world;
		}
		int gates = Math.max(24, Math.min(160, ConfigMisc.radar_grid_resolution));
		long key = radar.getPos().toLong();
		RadarScanner s = CACHE.get(key);
		if(s == null || s.vol.gates != gates) {
			s = new RadarScanner(gates);
			CACHE.put(key, s);
		}
		return s;
	}

	public static RadarScanner peek(BlockPos pos) {
		return CACHE.get(pos.toLong());
	}

	public static void reset() {
		for(RadarScanner s : CACHE.values()) {
			s.mesh = new float[0];
			s.meshVerts = 0;
			s.meshMode = -1;
			s.snaps.clear();
			s.vol.clear();
		}
		CACHE.clear();
	}

	public void advance(TileRadar radar, double now) {
		lastUse = (long)now;
		World world = radar.getWorld();
		if(world == null) return;
		long tick = world.getTotalWorldTime();
		double newRange = Math.max(64.0D, radar.pingRange) * 0.5D;
		if(newRange != vol.range) {
			vol.range = newRange;
			vol.gateLen = vol.range / vol.gates;
			vol.clear();
			rayCursor = 0;
			meshDirty = true;
		}
		int period = Math.max(20, ConfigMisc.radar_sweep_ticks);
		double step = 360.0D/RAYS;
		if(lastTick < 0L) lastTick = tick;
		long dt = tick - lastTick;
		if(dt <= 0L) {
			azimuth = (rayCursor + rayAcc)*step;
			return;
		}

		lastTick = tick;
		rebuild(radar, tick);
		if(ConfigMisc.radar_show_blockage) heights.clear();
		rayAcc += dt*RAYS/(double)period;
		int n = (int)rayAcc;
		rayAcc -= n;
		if(n > RAYS) n = RAYS;
		if(n > 0) meshDirty = true;
		for(int i = 0; i < n; i++) {
			measureRay(radar, rayCursor, tick);
			rayCursor++;
			if(rayCursor >= RAYS) rayCursor = 0;
		}
		azimuth = (rayCursor + rayAcc)*step;
		evict(now);
	}

	private void rebuild(TileRadar radar, long tick) {
		shapeCount = 0;
		snaps.clear();
		WeatherManagerClient wm = ClientTickHandler.weatherManager;
		if(wm == null) return;
		BlockPos pos = radar.getPos();
		double centerX = pos.getX() + 0.5D;
		double centerZ = pos.getZ() + 0.5D;
		double reach = vol.range;
		for(FrontObject front : wm.getFronts()) {
			if(front == null) continue;
			for(WeatherObject wo : front.getWeatherObjects()) {
				if(!(wo instanceof StormObject) || wo.isDead) continue;
				StormObject so = (StormObject)wo;
				if(!so.hasDownfall() && !so.isHailing() && so.flyingBlocks <= 0) continue;
				double radius = Math.max(40.0D, so.size);
				if(Math.abs(so.pos.posX - centerX) > reach + radius*1.6D) continue;
				if(Math.abs(so.pos.posZ - centerZ) > reach + radius*1.6D) continue;
				if(shapeCount < shapes.length) shapes[shapeCount++] = RadarShapes.makeShape(so, tick);
				if(so.stage >= Stage.TORNADO.getStage() && Math.abs(so.pos.posX - centerX) <= reach && Math.abs(so.pos.posZ - centerZ) <= reach) {
					RadarReflectivity.StormSnap snap = new RadarReflectivity.StormSnap();
					snap.px = so.pos.posX;
					snap.pz = so.pos.posZ;
					snap.mx = so.motion.posX;
					snap.mz = so.motion.posZ;
					snap.stage = so.stage;
					snap.id = so.getUUID();
					snaps.add(snap);
				}
			}
		}
	}

	private int terrain(World world, double x, double z) {
		int bx = (int)Math.floor(x), bz = (int)Math.floor(z);
		long key = ((long)bx & 0x3FFFFFFL) << 26 | ((long)bz & 0x3FFFFFFL);
		Integer cached = heights.get(key);
		if(cached != null) return cached.intValue();
		BlockPos pos = new BlockPos(bx, 0, bz);
		int h = world.isBlockLoaded(pos) ? WeatherUtilBlock.getPrecipitationHeightSafe(world, pos).getY() : 0;
		heights.put(key, Integer.valueOf(h));
		return h;
	}

	private void measureRay(TileRadar radar, int ray, long tick) {
		World world = radar.getWorld();
		BlockPos rp = radar.getPos();
		double rx = rp.getX() + 0.5D, ry = rp.getY() + 1.0D, rz = rp.getZ() + 0.5D;
		double phi = Math.toRadians(ray*360.0D/RAYS);
		double dx = Math.sin(phi), dz = -Math.cos(phi);
		boolean blockage = ConfigMisc.radar_show_blockage;
		boolean blocked = false;

		for(int g = 0; g < vol.gates; g++) {
			int idx = vol.idx(ray, g);
			vol.stamp[idx] = (int)tick;
			vol.flags[idx] = 0;
			vol.z[idx] = RadarVolume.NONE;
			vol.v[idx] = 0.0F;
			vol.rho[idx] = 0.0F;
			if(blocked) {
				vol.flags[idx] = RadarVolume.BLOCKED;
				continue;
			}

			double r = (g + 0.5D)*vol.gateLen;
			double x = rx + dx*r, z = rz + dz*r;

			if(blockage && terrain(world, x, z) > ry + r*0.0087D) {
				blocked = true;
				vol.flags[idx] = RadarVolume.BLOCKED;
				continue;
			}

			RadarShapes.sample(shapes, shapeCount, x, z, tick, dx, dz, out);
			if(out.dbz > 0.0D) {
				vol.z[idx] = (float)out.dbz;
				if(out.snow) vol.flags[idx] |= RadarVolume.SNOW;
			}
			if(out.hasV) {
				vol.v[idx] = (float)out.radial;
				vol.flags[idx] |= RadarVolume.HASV;
			}
			if(out.hasCC) vol.rho[idx] = (float)out.cc;
		}
	}


	private void evict(double now) {
		if(CACHE.size() <= 6) return;
		Iterator<Map.Entry<Long, RadarScanner>> it = CACHE.entrySet().iterator();
		while(it.hasNext()) {
			RadarScanner s = it.next().getValue();
			if(now - s.lastUse > 1200.0D || now < s.lastUse) {
				s.mesh = new float[0];
				s.meshVerts = 0;
				s.snaps.clear();
				it.remove();
			}
		}
	}
}