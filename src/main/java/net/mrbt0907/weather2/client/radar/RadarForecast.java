package net.mrbt0907.weather2.client.radar;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.api.weather.WeatherEnum.Stage;
import net.mrbt0907.weather2.registry.BlockRegistry;
import net.mrbt0907.weather2.weather.storm.StormObject;

@SideOnly(Side.CLIENT)
public class RadarForecast {
	public static final double FORECAST_TICKS = 3600.0D;
	public static float alphaMul = 1.0F;
	public static boolean hasUpgrade(World world, BlockPos pos) {
		if(world == null) return false;
		BlockPos[] around = {pos.add(1, 0, 0), pos.add(-1, 0, 0), pos.add(0, 0, 1), pos.add(0, 0, -1), pos.add(0, -1, 0)};
		for(int i = 0; i < around.length; i++) {
			Block block = world.getBlockState(around[i]).getBlock();
			if(block == BlockRegistry.radar_upgrade) return true;
		}
		return false;
	}

	public static boolean isTracked(StormObject so) {
		return so != null && !so.isDead && so.stage >= Stage.TORNADO.getStage();
	}

	public static double speed(StormObject so) {
		return Math.sqrt(so.motion.posX * so.motion.posX + so.motion.posZ * so.motion.posZ);
	}

	public static double widthAt(double dist) {
		return 12.0D + dist * 0.25D;
	}

	public static double trackLength(StormObject so, double range) {
		return Math.min(speed(so) * FORECAST_TICKS, range * 0.6D);
	}

	public static void drawCone(double x, double y, double z, StormObject so, double offX, double offZ, double range, double plate) {
		double speed = speed(so);
		if(speed < 0.002D) return;
		double dirX = so.motion.posX / speed;
		double dirZ = so.motion.posZ / speed;
		double perpX = -dirZ;
		double perpZ = dirX;
		double length = trackLength(so, range);
		double scale = plate / range;
		double half = plate / 2.0D;
		int segments = 16;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x + 0.5F, (float) y + 1.115F, (float) z + 0.5F);
		GlStateManager.disableLighting();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		GlStateManager.disableTexture2D();
		GlStateManager.disableCull();
		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buf = tess.getBuffer();
		buf.begin(7, DefaultVertexFormats.POSITION_COLOR);
		for(int i = 0; i < segments; i++) {
			double d0 = length * i / segments;
			double d1 = length * (i + 1) / segments;
			double w0 = widthAt(d0);
			double w1 = widthAt(d1);
			float alpha = 0.32F - 0.12F * i / segments;
			vert(buf, offX + dirX * d0 + perpX * w0, offZ + dirZ * d0 + perpZ * w0, scale, half, 1.0F, 1.0F, 1.0F, alpha);
			vert(buf, offX + dirX * d0 - perpX * w0, offZ + dirZ * d0 - perpZ * w0, scale, half, 1.0F, 1.0F, 1.0F, alpha);
			vert(buf, offX + dirX * d1 - perpX * w1, offZ + dirZ * d1 - perpZ * w1, scale, half, 1.0F, 1.0F, 1.0F, alpha);
			vert(buf, offX + dirX * d1 + perpX * w1, offZ + dirZ * d1 + perpZ * w1, scale, half, 1.0F, 1.0F, 1.0F, alpha);
		}

		double mark = 2.5D;
		vert(buf, offX + perpX * mark, offZ + perpZ * mark, scale, half, 0.9F, 0.1F, 0.1F, 0.9F);
		vert(buf, offX - perpX * mark, offZ - perpZ * mark, scale, half, 0.9F, 0.1F, 0.1F, 0.9F);
		vert(buf, offX + dirX * length - perpX * mark, offZ + dirZ * length - perpZ * mark, scale, half, 0.9F, 0.1F, 0.1F, 0.9F);
		vert(buf, offX + dirX * length + perpX * mark, offZ + dirZ * length + perpZ * mark, scale, half, 0.9F, 0.1F, 0.1F, 0.9F);
		for(int i = 1; i <= 3; i++) {
			double dist = Math.min(length, speed * 1200.0D * i);
			double mx = offX + dirX * dist;
			double mz = offZ + dirZ * dist;
			double mHalf = 7.0D;
			vert(buf, mx - mHalf, mz - mHalf, scale, half, 1.0F, 1.0F, 1.0F, 0.95F);
			vert(buf, mx - mHalf, mz + mHalf, scale, half, 1.0F, 1.0F, 1.0F, 0.95F);
			vert(buf, mx + mHalf, mz + mHalf, scale, half, 1.0F, 1.0F, 1.0F, 0.95F);
			vert(buf, mx + mHalf, mz - mHalf, scale, half, 1.0F, 1.0F, 1.0F, 0.95F);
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

	private static void vert(BufferBuilder buf, double wx, double wz, double scale, double half, float r, float g, float b, float a) {
		a *= alphaMul;
		double px = Math.max(-half, Math.min(half, wx * scale));
		double pz = Math.max(-half, Math.min(half, wz * scale));
		buf.pos(px, 0.0D, pz).color(r, g, b, a).endVertex();
	}

	public static String heading(StormObject so) {
		double mx = so.motion.posX;
		double mz = so.motion.posZ;
		if (Math.sqrt(mx * mx + mz * mz) < 0.002D)
			return "Stationary";
		double deg = Math.toDegrees(Math.atan2(mx, -mz));
		if (deg < 0.0D) deg += 360.0D;
		String[] names = { "N", "NE", "E", "SE", "S", "SW", "W", "NW" };
		return "Heading " + names[(int) Math.round(deg / 45.0D) % 8];
	}

	public static String etaText(StormObject so, double offX, double offZ) {
		double speed = speed(so);
		if(speed < 0.002D) return null;
		double dirX = so.motion.posX / speed;
		double dirZ = so.motion.posZ / speed;
		double toRadarX = -offX;
		double toRadarZ = -offZ;
		double along = toRadarX * dirX + toRadarZ * dirZ;
		double cross = Math.abs(toRadarX * dirZ - toRadarZ * dirX);
		if(along <= 0.0D || cross > widthAt(along)) return null;
		int seconds = (int) (along / speed / 20.0D);
		return seconds > 3600 ? null : String.format("Radar hit in %d:%02d", seconds / 60, seconds % 60);
	}
}