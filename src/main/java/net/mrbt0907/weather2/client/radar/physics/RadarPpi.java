package net.mrbt0907.weather2.client.radar.physics;

import java.util.Arrays;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.config.ConfigMisc;

/**Plot the volume measured at polar cradles, using range rings and sweeping*/
public final class RadarPpi
{
	public static final int MODE_Z = 0, MODE_V = 1, MODE_RHO = 2;
	private static final double[] DBZ = {15.0D, 20.0D, 25.0D, 30.0D, 35.0D, 40.0D, 45.0D, 50.0D, 55.0D, 60.0D, 65.0D, 70.0D};
	private static final int[] ZCOL = {0x7CE7FC, 0x02FD02, 0x01C501, 0x008E00, 0xFDC802, 0xE5BD00, 0xFD9500, 0xFD0000, 0xD40000, 0xBC0000, 0xF800FD, 0x985496};
	private static final int[] SNOWCOL = {0xA8D8F0, 0x6FB6E0, 0x3D8FC4, 0xE8F4FF};
	private static final double[] VEL = {1.5D, 4.0D, 7.0D, 11.0D, 15.0D, 20.0D, 26.0D, 33.0D};
	private static final int[] VIN = {0x9FE89F, 0x5FD85F, 0x20C020, 0x00A000, 0x008000, 0x00D8D8, 0x0090FF, 0xE0FFFF};
	private static final int[] VOUT = {0xE89F9F, 0xD85F5F, 0xC02020, 0xA00000, 0x800000, 0xD84000, 0xFF9000, 0xFFFF00};
	private static final double[] CC = {0.20D, 0.35D, 0.50D, 0.60D, 0.70D, 0.80D, 0.85D, 0.90D, 0.93D, 0.96D, 0.98D};
	private static final int[] CCCOL = {0x404040, 0x2050A0, 0x3080D0, 0x40C0E0, 0x30C060, 0xA0D040, 0xE0D020, 0xF09020, 0xE04020, 0xE06080, 0xC02060};
	private RadarPpi() {}
	public static void render(TileRadar radar, double x, double y, double z, int mode, double now) {
		RadarScanner sc = RadarScanner.get(radar);
		if(sc == null) return;
		sc.advance(radar, now);
		if(sc.meshDirty || sc.meshMode != mode) {
			build(sc, mode, now);
			sc.meshDirty = false;
			sc.meshMode = mode;
		}
		float plate = (radar.renderRange - 0.5F)*2.0F;
		draw(sc, x, y, z, plate);
		rings(x, y, z, plate);
	}

	private static void build(RadarScanner sc, int mode, double now) {
		RadarVolume v = sc.vol;
		int p = 0;
		float step = (float)(2.0D*Math.PI/v.rays);
		double period = Math.max(20, ConfigMisc.radar_sweep_ticks);
		float[] rgba = new float[4];
		for(int i = 0; i < v.rays; i++) {
			float a0 = i*step, a1 = (i + 1)*step;
			float s0 = (float)Math.sin(a0), c0 = (float)-Math.cos(a0);
			float s1 = (float)Math.sin(a1), c1 = (float)-Math.cos(a1);
			for(int g = 0; g < v.gates; g++) {
				int idx = v.idx(i, g);
				if(!color(v, idx, mode, rgba)) continue;
				float age = (float)(now - v.stamp[idx]);
				rgba[3] *= (float)Math.max(0.45D, 1.0D - 0.40D*age/period);
				float r0 = g/(float)v.gates*0.5F, r1 = (g + 1)/(float)v.gates*0.5F;
				p = vert(sc, p, s0*r0, c0*r0, rgba);
				p = vert(sc, p, s0*r1, c0*r1, rgba);
				p = vert(sc, p, s1*r1, c1*r1, rgba);
				p = vert(sc, p, s1*r0, c1*r0, rgba);
			}
		}
		sc.meshVerts = p/7;
	}

	private static boolean color(RadarVolume v, int idx, int mode, float[] out) {
		if((v.flags[idx] & RadarVolume.BLOCKED) != 0) {
			if(mode != MODE_Z) return false;
			out[0] = 0.10F; out[1] = 0.10F; out[2] = 0.12F; out[3] = 0.35F;
			return true;
		}
		int c;
		float a = 0.85F;
		if(mode == MODE_Z) {
			float z = v.z[idx];
			if(z == RadarVolume.NONE) return false;
			if(z < DBZ[0]) {
				if(!ConfigMisc.radar_show_drizzle) return false;
				out[0] = 0.55F; out[1] = 0.75F; out[2] = 0.60F; out[3] = 0.35F;
				return true;
			}
			if((v.flags[idx] & RadarVolume.SNOW) != 0) {
				c = SNOWCOL[z >= 45.0F ? 3 : z >= 35.0F ? 2 : z >= 25.0F ? 1 : 0];
			} else {
				c = ZCOL[ZCOL.length - 1];
				for(int i = DBZ.length - 1; i >= 0; i--)
					if(z >= DBZ[i]) {
						c = ZCOL[i];
						break;
					}
			}
			a = z < 20.0F ? 0.55F : 0.85F;
		} else if(mode == MODE_V) {
			if((v.flags[idx] & RadarVolume.HASV) == 0) return false;
			double val = v.v[idx];
			double abs = Math.abs(val);
			if(abs < VEL[0]) {
				out[0] = 0.45F; out[1] = 0.45F; out[2] = 0.45F; out[3] = 0.35F;
				return true;
			}
			int band = VEL.length - 1;
			for(int i = VEL.length - 1; i >= 0; i--) {
				if(abs >= VEL[i]) {
					band = i;
					break;
				}
			}
			c = val < 0.0D ? VIN[band] : VOUT[band];
		} else {
			double r = v.rho[idx];
			if(r <= 0.0D) return false;
			int band = 0;
			for(int i = CC.length - 1; i >= 0; i--) {
				if(r >= CC[i]) {
					band = i; 
					break;
				}
			}
			c = CCCOL[band];
		}
		out[0] = (c >> 16 & 0xFF)/255.0F;
		out[1] = (c >> 8 & 0xFF)/255.0F;
		out[2] = (c & 0xFF)/255.0F;
		out[3] = a;
		return true;
	}

	private static int vert(RadarScanner sc, int p, float x, float z, float[] c) {
		if(p + 7 > sc.mesh.length) {
			int len = Math.max(4096, sc.mesh.length*2);
			while(len < p + 7) len *= 2;
			sc.mesh = Arrays.copyOf(sc.mesh, len);
		}
		sc.mesh[p++] = x;
		sc.mesh[p++] = 0.0F;
		sc.mesh[p++] = z;
		sc.mesh[p++] = c[0];
		sc.mesh[p++] = c[1];
		sc.mesh[p++] = c[2];
		sc.mesh[p++] = c[3];
		return p;
	}

	private static void draw(RadarScanner sc, double x, double y, double z, float plate) {
		if(sc.meshVerts == 0) return;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float)x + 0.5F, (float)y + 1.105F, (float)z + 0.5F);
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
		for(int i = 0; i < sc.meshVerts; i++) {
			int p = i*7;
			buf.pos(sc.mesh[p], sc.mesh[p + 1], sc.mesh[p + 2]).color(sc.mesh[p + 3], sc.mesh[p + 4], sc.mesh[p + 5], sc.mesh[p + 6]).endVertex();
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

	private static void rings(double x, double y, double z, float plate) {
		GlStateManager.pushMatrix();
		GlStateManager.translate((float)x + 0.5F, (float)y + 1.108F, (float)z + 0.5F);
		GlStateManager.disableLighting();
		GlStateManager.disableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buf = tess.getBuffer();
		buf.begin(2, DefaultVertexFormats.POSITION_COLOR);
		for(int k = 1; k <= 4; k++) {
			double r = plate*0.5D*k/4.0D;
			for(int i = 0; i <= 64; i++) {
				double a = i*2.0D*Math.PI/64.0D;
				buf.pos(Math.sin(a)*r, 0.0D, -Math.cos(a)*r).color(1.0F, 1.0F, 1.0F, 0.12F).endVertex();
			}
		}

		tess.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableTexture2D();
		GlStateManager.enableLighting();
		GlStateManager.disableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
	}

	public static void sweep(TileRadar radar, double x, double y, double z, double now) {
		RadarScanner sc = RadarScanner.peek(radar.getPos());
		double angle;
		if(sc != null) {
			angle = Math.toRadians(sc.azimuth);
		} else {
			double period = Math.max(1, radar.pingRate);
			angle = (now%period)/period*Math.PI*2.0D;
		}
		double half = radar.renderRange - 0.5D;
		int segments = 14;
		double trail = Math.toRadians(45.0D);

		GlStateManager.pushMatrix();
		GlStateManager.translate((float)x + 0.5F, (float)y + 1.112F, (float)z + 0.5F);
		GlStateManager.disableLighting();
		GlStateManager.disableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		GlStateManager.disableCull();

		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buf = tess.getBuffer();
		buf.begin(4, DefaultVertexFormats.POSITION_COLOR);
		for(int i = 0; i < segments; i++) {
			double a0 = angle - trail*i/segments;
			double a1 = angle - trail*(i + 1)/segments;
			float al0 = 0.45F*(1.0F - (float)i/segments);
			float al1 = 0.45F*(1.0F - (float)(i + 1)/segments);
			buf.pos(0.0D, 0.0D, 0.0D).color(0.35F, 1.0F, 0.95F, al0).endVertex();
			buf.pos(Math.sin(a0)*half, 0.0D, -Math.cos(a0)*half).color(0.35F, 1.0F, 0.95F, al0).endVertex();
			buf.pos(Math.sin(a1)*half, 0.0D, -Math.cos(a1)*half).color(0.35F, 1.0F, 0.95F, al1).endVertex();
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
}