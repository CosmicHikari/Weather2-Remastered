package net.mrbt0907.weather2.client.radar.physics;

import java.util.Random;

import net.mrbt0907.weather2.api.weather.WeatherEnum.Stage;
import net.mrbt0907.weather2.config.ConfigMisc;
import net.mrbt0907.weather2.util.Maths.Vec3;
import net.mrbt0907.weather2.weather.storm.StormObject;

public final class RadarShapes
{
	private static final double[] EF_MPH = {65.0D, 92.0D, 119.0D, 146.0D, 173.0D, 200.0D};
	private static final double[] SS_MPH = {74.0D, 96.0D, 111.0D, 130.0D, 155.0D};
	private static final double MPH_TO_MS = 0.44704D;
	private RadarShapes() {}

	public static final class Shape
	{
		public StormObject storm;
		public double cx, cz, radius, peak, fx, fz, stretch = 1.0D;
		public double eyeR, wallR;
		public boolean tornadic, cyclone, supercell, hookOutside, hail;
		public int ef, variant;
		public double minX, maxX, minZ, maxZ;
		public double hookMinX, hookMaxX, hookMinZ, hookMaxZ;
		public double[] hookX, hookZ, hookW, hookDbz;
		public final Vec3 probe = new Vec3();
	}

	public static final class Out
	{
		public double dbz, radial, cc;
		public boolean snow, hasV, hasCC;

		public void reset()
		{
			dbz = 0.0D;
			radial = 0.0D;
			cc = 1.0D;
			snow = false;
			hasV = false;
			hasCC = false;
		}
	}

	public static Shape makeShape(StormObject so, long worldTime)
	{
		Shape shape = new Shape();
		shape.storm = so;
		shape.radius = Math.max(40.0D, so.size);
		int stage = so.stage;
		int ef = Math.max(0, Math.min(5, stage - Stage.TORNADO.getStage()));

		shape.ef = ef;
		shape.tornadic = so.isTornado() && stage >= Stage.TORNADO.getStage();
		shape.cyclone = so.isCyclone() && stage >= Stage.TORNADO.getStage();
		shape.supercell = so.isTornado() && stage >= Stage.SEVERE.getStage();
		shape.hail = so.isHailing();
		if(shape.supercell) shape.peak = 52.0D + (shape.tornadic ? ef * 1.2D : 0.0D);
		else if(stage >= Stage.TORNADO.getStage()) shape.peak = 56.0D + ef * 1.8D;
		else if(stage >= Stage.SEVERE.getStage()) shape.peak = 50.0D;
		else if(stage >= Stage.THUNDER.getStage()) shape.peak = 45.0D;
		else shape.peak = 30.0D + Math.min(8.0D, so.rain / 100.0D);

		double mx = so.motion.posX;
		double mz = so.motion.posZ;
		double speed = Math.sqrt(mx * mx + mz * mz);
		if(speed < 1.0E-4D) {
			mx = 1.0D;
			mz = 0.3D;
			speed = Math.sqrt(mx * mx + mz * mz);
		}
		shape.fx = mx / speed;
		shape.fz = mz / speed;
		shape.hookOutside = true;

		if(shape.supercell)
		{
			double turn = (rand(so, 4L).nextDouble() - 0.5D) * 0.9D + 0.12D * Math.sin(worldTime * 0.0015D + salt(so));
			double cos = Math.cos(turn);
			double sin = Math.sin(turn);
			double nx = shape.fx * cos - shape.fz * sin;
			double nz = shape.fx * sin + shape.fz * cos;
			shape.fx = nx;
			shape.fz = nz;
			shape.stretch = 0.85D + rand(so, 5L).nextDouble() * 0.5D;
			shape.hookOutside = rand(so, 3L).nextBoolean();
		}

		if(shape.cyclone) {
			shape.eyeR = eyeRadius(so);
			shape.wallR = shape.eyeR + Math.max(25.0D, so.size * 0.15D);
		}
		if(shape.tornadic)
		{
			shape.variant = tornadoVariant(so);
			double hookWidthMul = shape.variant == 0 ? 0.6D : shape.variant == 2 ? 1.8D : 1.0D;
			double hookSpan = Math.PI * (shape.variant == 0 ? 1.6D : shape.variant == 2 ? 1.1D : 1.45D);
			double hookReach = shape.variant == 0 ? 0.30D : shape.variant == 2 ? 0.45D : 0.36D;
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
			double hookRadius = shape.radius * hookReach;
			double baseAngle = Math.atan2(shape.fz, shape.fx);
			for(int i = 0; i < points; i++)
			{
				double t = (double) i / (points - 1);
				double angle = baseAngle - (1.0D - t) * hookSpan;
				double dist = hookRadius * (0.18D + 0.82D * t);
				shape.hookX[i] = so.pos.posX + Math.cos(angle) * dist;
				shape.hookZ[i] = so.pos.posZ + Math.sin(angle) * dist;
				shape.hookW[i] = Math.max(10.0D, shape.radius * (0.045D + 0.08D * t) * hookWidthMul);
				shape.hookDbz[i] = shape.peak - 4.0D - 12.0D * (1.0D - t);
				double pad = shape.hookW[i] * 1.6D;
				shape.hookMinX = Math.min(shape.hookMinX, shape.hookX[i] - pad);
				shape.hookMaxX = Math.max(shape.hookMaxX, shape.hookX[i] + pad);
				shape.hookMinZ = Math.min(shape.hookMinZ, shape.hookZ[i] - pad);
				shape.hookMaxZ = Math.max(shape.hookMaxZ, shape.hookZ[i] + pad);
			}
		}
		else
		{
			shape.cx = so.pos.posX;
			shape.cz = so.pos.posZ;
		}
		double pad = shape.radius * 2.5D;
		shape.minX = shape.cx - pad;
		shape.maxX = shape.cx + pad;
		shape.minZ = shape.cz - pad;
		shape.maxZ = shape.cz + pad;
		return shape;
	}

	/**Una pasada por punto: reflectividad, velocidad radial y correlacion.*/
	public static void sample(Shape[] shapes, int count, double wx, double wz, long time, double ux, double uz, Out out)
	{
		out.reset();
		double bestV = 0.0D, bestCC = 0.0D;
		double drift = time * 0.002D;
		for(int i = 0; i < count; i++)
		{
			Shape s = shapes[i];
			if(wx < s.minX || wx > s.maxX || wz < s.minZ || wz > s.maxZ) continue;
			StormObject so = s.storm;
			s.probe.posX = wx;
			s.probe.posZ = wz;
			float echo = so.getDownfall(s.probe);

			double dbz = dbzAt(s, wx, wz, time, echo);
			if(dbz > out.dbz)
			{
				out.dbz = dbz;
				out.snow = so.temperature <= 0.0F;
			}

			double dx = wx - so.pos.posX;
			double dz = wz - so.pos.posZ;
			double r = Math.sqrt(dx * dx + dz * dz);
			if(r > so.size * 1.3D) continue;
			if(echo > 0.0F || s.hail)
			{
				double w = echo + (s.hail ? 100.0D : 0.0D);
				if(w > bestV)
				{
					bestV = w;
					out.radial = radialAt(s, r, dx, dz, wx, wz, ux, uz, drift);
					out.hasV = true;
				}
			}

			double debris = debrisAt(so, wx, wz);
			if(echo > 0.0F || debris > 0.0D)
			{
				double w = echo + debris * 200.0D;
				if(w > bestCC)
				{
					bestCC = w;
					out.cc = ccAt(s, r, wx, wz, debris, drift);
					out.hasCC = true;
				}
			}
		}
	}

	private static double dbzAt(Shape shape, double wx, double wz, long worldTime, float real)
	{
		if(real <= 0.0F && !shape.hail) return 0.0D;
		double seed = salt(shape.storm) * 17.13D;
		double drift = worldTime * 0.002D;
		double noiseA = fbm(wx / 70.0D + seed, wz / 70.0D - seed + drift);
		double noiseB = fbm(wx / 25.0D - seed * 0.7D + drift, wz / 25.0D + seed);
		double dbz = 0.0D;

		if(shape.cyclone)
		{
			double cdx = wx - shape.storm.pos.posX;
			double cdz = wz - shape.storm.pos.posZ;
			double dist = Math.sqrt(cdx * cdx + cdz * cdz);
			double norm = dist / (shape.radius * 1.4D);
			if(norm < 1.2D)
			{
				double angle = Math.atan2(cdz, cdx);
				double band = Math.cos(2.0D * angle + norm * 9.0D + noiseA);
				double value = shape.peak - 38.0D * norm + band * 10.0D + noiseB * 4.0D;
				if(shape.eyeR > 0.0D && dist < shape.eyeR)
				{
					double t = dist / shape.eyeR;
					value = 5.0D + (shape.peak - 5.0D) * Math.pow(t, 8.0D);
				}
				else if(dist < shape.wallR)
					value = shape.peak - 2.0D + noiseB * 3.0D;
				dbz = Math.max(dbz, value);
			}
			return gate(dbz, real);
		}

		double dx = wx - shape.cx;
		double dz = wz - shape.cz;
		double along = dx * shape.fx + dz * shape.fz;
		double cross = -dx * shape.fz + dz * shape.fx;
		double radiusAlong = shape.radius * (shape.tornadic ? (along >= 0.0D ? 1.15D : (shape.hookOutside ? 0.5D : 0.95D)) : 1.0D) * shape.stretch;
		double radiusCross = shape.radius * (shape.tornadic ? 0.75D : 0.9D) / Math.sqrt(shape.stretch);
		double norm = Math.sqrt((along / radiusAlong) * (along / radiusAlong) + (cross / radiusCross) * (cross / radiusCross));
		norm *= 1.0D + 0.28D * noiseA;
		if(norm < 1.3D)
		{
			double value = shape.peak - 40.0D * Math.pow(norm, 1.35D) + noiseB * 6.0D;
			if(shape.hail)
			{
				boolean large = largeHail(shape.storm);
				double wide = large ? 1.4D : 1.0D;
				double boost = large ? 22.0D : 16.0D;
				value += boost * Math.exp(-(norm / (0.75D * wide)) * (norm / (0.75D * wide)));
			}
			if(shape.tornadic)
			{
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = (6.0D + shape.radius * 0.035D) * (shape.variant == 2 ? 2.0D : shape.variant == 0 ? 0.6D : 1.0D);
				if(coreDist < coreRadius) value -= 28.0D * (1.0D - coreDist / coreRadius);
			}
			dbz = Math.max(dbz, value);
		}

		if(shape.tornadic && shape.hookX != null && wx >= shape.hookMinX && wx <= shape.hookMaxX && wz >= shape.hookMinZ && wz <= shape.hookMaxZ)
		{
			double best = 1.0E9D;
			int bestIndex = 0;
			for(int i = 0; i < shape.hookX.length; i++)
			{
				double hdx = wx - shape.hookX[i];
				double hdz = wz - shape.hookZ[i];
				double hNorm = Math.sqrt(hdx * hdx + hdz * hdz) / shape.hookW[i];
				if(hNorm < best)
				{
					best = hNorm;
					bestIndex = i;
				}
			}
			if(best < 1.6D) dbz = Math.max(dbz, shape.hookDbz[bestIndex] - 18.0D * best * best + noiseB * 4.0D);
			if(shape.ef >= 2)
			{
				double sdx = wx - shape.storm.pos.posX;
				double sdz = wz - shape.storm.pos.posZ;
				double coreDist = Math.sqrt(sdx * sdx + sdz * sdz);
				double coreRadius = 6.0D + shape.radius * 0.035D;
				if(coreDist < coreRadius) dbz = Math.max(dbz, 64.0D + shape.ef * 1.5D - 10.0D * (coreDist / coreRadius));
			}
		}

		if(shape.tornadic && shape.storm.flyingBlocks > 20)
		{
			double ddx = wx - shape.storm.posGround.posX;
			double ddz = wz - shape.storm.posGround.posZ;
			double dd = Math.sqrt(ddx * ddx + ddz * ddz);
			double dr = 20.0D + shape.radius * 0.1D;
			if(dd < dr) dbz = Math.max(dbz, 55.0D + 10.0D * (1.0D - dd / dr));
		}
		return gate(dbz, real);
	}

	private static double gate(double dbz, float real)
	{
		if(dbz <= 0.0D) return 0.0D;
		if(real <= 0.0F) return ConfigMisc.radar_show_drizzle ? dbz * 0.35D : 0.0D;
		double realDbz = 10.0D * Math.log10(200.0D * Math.pow(Math.pow(real / 100.0D, 3.0D) * 0.2D, 1.6D) + 1.0D);
		double out = Math.max(dbz * 0.7D, Math.min(dbz, realDbz + 12.0D));
		return ConfigMisc.radar_show_drizzle ? Math.max(out, 11.0D) : out;
	}

	private static double radialAt(Shape s, double r, double dx, double dz, double wx, double wz, double ux, double uz, double drift)
	{
		StormObject so = s.storm;
		double peak = peakWind(so);
		double core = coreRadius(so);
		double rr = Math.max(r, 0.001D);
		double vt = r < core ? peak * (r / core) : peak * Math.pow(core / rr, 0.6D);
		double vx = so.motion.posX * 20.0D + (-dz / rr) * vt;
		double vz = so.motion.posZ * 20.0D + (dx / rr) * vt;
		return vx * ux + vz * uz + 1.2D * fbm(wx / 45.0D, wz / 45.0D + drift);
	}

	private static double ccAt(Shape s, double r, double wx, double wz, double debris, double drift)
	{
		StormObject so = s.storm;
		double value = so.temperature <= 0.0F ? 0.965D : 0.985D;
		if(so.isHailing())
		{
			boolean large = largeHail(so);
			double core = so.size * (large ? 0.55D : 0.40D);
			double f = core <= 0.0D ? 0.0D : Math.max(0.0D, 1.0D - r / core);
			double amount = Math.max(0.0D, Math.min(1.0D, (so.hail - 100.0D) / 150.0D));
			value -= f * ((large ? 0.14D : 0.06D) + 0.08D * amount);
		}
		if(debris > 0.0D) value -= 0.42D * debris;
		value += 0.012D * fbm(wx / 55.0D, wz / 55.0D + drift);
		return Math.max(0.20D, Math.min(1.0D, value));
	}

	public static double debrisAt(StormObject so, double wx, double wz)
	{
		if(!so.isTornado() || so.stage < Stage.TORNADO.getStage() || so.flyingBlocks <= 0) return 0.0D;
		double dx = wx - so.posGround.posX;
		double dz = wz - so.posGround.posZ;
		double d = Math.sqrt(dx * dx + dz * dz);
		double radius = Math.max(25.0D, so.funnelSize * 0.8D);
		if(d >= radius) return 0.0D;
		return Math.min(1.0D, so.flyingBlocks / 40.0D) * (1.0D - d / radius);
	}

	public static double peakWind(StormObject so)
	{
		if(so.stage >= Stage.TORNADO.getStage())
		{
			int idx = Math.max(0, Math.min(5, so.stage - Stage.TORNADO.getStage()));
			double mph = so.isCyclone() ? SS_MPH[Math.min(idx, 4)] : EF_MPH[idx];
			return mph * MPH_TO_MS;
		}
		if(so.stage >= Stage.SEVERE.getStage()) return 40.0D * MPH_TO_MS;
		if(so.stage >= Stage.THUNDER.getStage()) return 25.0D * MPH_TO_MS;
		return 12.0D * MPH_TO_MS;
	}

	public static double coreRadius(StormObject so)
	{
		if(so.stage >= Stage.TORNADO.getStage()) return Math.max(8.0D, so.funnelSize * 0.5D);
		return Math.max(20.0D, so.size * 0.25D);
	}

	public static double eyeRadius(StormObject so)
	{
		int cat = Math.max(0, Math.min(5, so.stage - Stage.TORNADO.getStage()));
		double p = Math.max(0.0D, Math.min(1.0D, so.intensity - (so.stage - 1)));
		double open = cat < 3 ? 0.0D : cat == 3 ? 0.6D * p : cat == 4 ? 0.6D + 0.3D * p : 0.9D + 0.1D * p;
		return Math.max(30.0D, so.size * 0.18D) * open;
	}

	public static int tornadoVariant(StormObject so)
	{
		return (int) Math.abs(so.getUUID().getMostSignificantBits() % 3L);
	}

	public static boolean largeHail(StormObject so)
	{
		return Math.abs(so.getUUID().getLeastSignificantBits() % 100L) < 30L;
	}

	private static Random rand(StormObject so, long salt)
	{
		return new Random(so.getUUID().getMostSignificantBits() * 31L + so.getUUID().getLeastSignificantBits() + salt * 0x9E3779B97F4A7C15L);
	}

	private static double salt(StormObject so)
	{
		return (so.getUUID().getLeastSignificantBits() & 0x7FFFFFFFL) % 1000L;
	}

	private static double hash(int x, int z)
	{
		int h = x * 374761393 + z * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		h ^= h >>> 16;
		return (h & 2147483647) / 2.147483647E9D * 2.0D - 1.0D;
	}

	private static double noise(double x, double z)
	{
		int ix = (int) Math.floor(x);
		int iz = (int) Math.floor(z);
		double fx = x - ix;
		double fz = z - iz;
		double sx = fx * fx * (3.0D - 2.0D * fx);
		double sz = fz * fz * (3.0D - 2.0D * fz);
		return (hash(ix, iz) * (1.0D - sx) + hash(ix + 1, iz) * sx) * (1.0D - sz) + (hash(ix, iz + 1) * (1.0D - sx) + hash(ix + 1, iz + 1) * sx) * sz;
	}

	private static double fbm(double x, double z)
	{
		return noise(x, z) * 0.6D + noise(x * 2.1D + 5.3D, z * 2.1D - 1.7D) * 0.3D + noise(x * 4.3D - 2.2D, z * 4.3D + 7.1D) * 0.1D;
	}
}