package net.mrbt0907.weather2.client.radar.physics;

import java.util.Arrays;

/**
 * Radar polar array: rays, X-rays, gates
 */
public final class RadarVolume
{
	public static final float NONE = -999.0F;
	public static final byte BLOCKED = 1;
	public static final byte SNOW = 2;
	public static final byte HASV = 4;
	public final int rays, gates;
	public final float[] z, v, rho;
	public final byte[] flags;
	public final int[] stamp;
	/**Range in blocks*/
	public double range, gateLen;
	public RadarVolume(int rays, int gates) {
		this.rays = rays;
		this.gates = gates;
		int n = rays*gates;
		z = new float[n];
		v = new float[n];
		rho = new float[n];
		flags = new byte[n];
		stamp = new int[n];
		clear();
	}

	public int idx(int ray, int gate) {
		return ray*gates + gate;
	}

	public void clear()
	{
		Arrays.fill(z, NONE);
		Arrays.fill(v, 0.0F);
		Arrays.fill(rho, 0.0F);
		Arrays.fill(flags, (byte)0);
		Arrays.fill(stamp, -100000);
	}
}