package net.mrbt0907.weather2.client.block;

import java.util.List;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.mrbt0907.weather2.api.weather.IWeatherRain;
import net.mrbt0907.weather2.api.weather.WeatherEnum.Stage;
import net.mrbt0907.weather2.block.tile.TileRadar;
import net.mrbt0907.weather2.client.NewSceneEnhancer;
import net.mrbt0907.weather2.client.event.ClientTickHandler;
import net.mrbt0907.weather2.client.radar.RadarCorrelation;
import net.mrbt0907.weather2.client.radar.RadarForecast;
import net.mrbt0907.weather2.client.radar.RadarReflectivity;
import net.mrbt0907.weather2.client.radar.RadarVelocity;
import net.mrbt0907.weather2.client.weather.WeatherManagerClient;
import net.mrbt0907.weather2.config.ConfigFront;
import net.mrbt0907.weather2.config.ConfigMisc;
import net.mrbt0907.weather2.config.ConfigStorm;
import net.mrbt0907.weather2.registry.ParticleRegistry;
import net.mrbt0907.weather2.util.Maths;
import net.mrbt0907.weather2.util.Maths.Vec3;
import net.mrbt0907.weather2.util.WeatherUtil;
import net.mrbt0907.weather2.weather.WeatherManagerServer;
import net.mrbt0907.weather2.weather.storm.StormObject;

public class RenderRadar extends TileEntitySpecialRenderer<TileEntity>
{
	@Override
	public void render(TileEntity tile, double x, double y, double z, float var8, int destroyStage, float alpha)
	{
		TileRadar radar = (TileRadar) tile;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float)x + 0.5F, (float)y+1.1F, (float)z + 0.5F);
		GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
		GlStateManager.disableLighting();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
		GlStateManager.depthMask(false);
		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder worldrenderer = tessellator.getBuffer();
		GlStateManager.disableTexture2D();
		worldrenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
		worldrenderer.pos((double)-(radar.renderRange - 0.5D), 0, -(double)(radar.renderRange - 0.5D)).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
	    worldrenderer.pos((double)-(radar.renderRange - 0.5D), 0, (double)(radar.renderRange - 0.5D)).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
	    worldrenderer.pos((double)(radar.renderRange - 0.5D), 0, (double)(radar.renderRange - 0.5D)).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
	    worldrenderer.pos((double)(radar.renderRange - 0.5D), 0, -(double)(radar.renderRange - 0.5D)).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
		tessellator.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableTexture2D();
		GlStateManager.enableLighting();
		GlStateManager.disableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
		float playerViewY = Minecraft.getMinecraft().getRenderManager().playerViewY;
		renderLivingLabel("\u00A76|", x, y + 1.2F, z, 1, 10, 10, playerViewY, 1.0F);
		if (ConfigMisc.debug_mode_radar)
		{
			EntityPlayer player = Minecraft.getMinecraft().player;
			if (player != null && ClientTickHandler.weatherManager != null)
			{
				NewSceneEnhancer scene = NewSceneEnhancer.instance();
				WeatherManagerClient wm = ClientTickHandler.weatherManager;
				float precipStr = Math.abs(scene.rain);
				String overcast = Math.round(scene.overcast * 100.0F) + "%";
				renderLivingLabel("Fog Strength: " + Maths.clamp(Math.round((scene.fogDensity * 400.0F) * scene.rain), 0, 100) + "%", x, y + 1.8F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Vanilla Weather Time: " + wm.weatherRainTime, x, y + 1.9F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Client Weather: " + (player.world.isThundering() ? "Thundering" : precipStr >= 0.5F ? "Heavy Rain" : precipStr >= 0.15F ? "Light Rain" : precipStr > 0.01F ? "Drizzle" : "Clear"), x, y + 2.0F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Server Weather: " + (wm.weatherID == 2 ? "Thunder" : wm.weatherID == 1 ? "Rain" : "Clear"), x, y + 2.1F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Precipitation Strength: " + Math.round(precipStr * 100.0F) + "%", x, y + 2.2F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Overcast Strength: " + overcast, x, y + 2.3F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("Today's Storm Probability: " + WeatherManagerServer.stormChanceToday + "%", x, y+1.7F, z, 1, 10, 10, playerViewY, 1.0F);
				renderLivingLabel("--------------------------", x, y + 2.4F, z, 1, 10, 10, playerViewY, 1.0F);
				if (radar.system != null && radar.system instanceof StormObject)
				{
					StormObject system = (StormObject) radar.system;
					renderLivingLabel("Rain/Hail: " + Maths.clamp(Math.round((system.rain - IWeatherRain.MINIMUM_DRIZZLE) * 10.0F / 3.0F) * 0.1F, 0.0F, 100.0F) + "%/" + Maths.clamp(system.hail - 100.0F, 0.0F, 100.0F) + "%", x, y + 2.5F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Stage Complete: " + (((system.intensity - system.stage + 1)) * 100.0F) + "%", x, y + 2.6F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Current Funnel Wind Speed: " + (long)WeatherUtil.toMph(system.windSpeed) + " MPH", x, y + 2.7F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Current Funnel Size: " + (long)system.funnelSize + " Blocks", x, y + 2.8F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Current Stage/MaxStage: " + system.stage + "/" + system.stageMax, x, y + 2.9F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Lifespan Multiplier: " + ((ConfigStorm.storm_lifespan_min / system.intensityRate) * 1000.0F) + "%", x, y + 3.0F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Size Multiplier: " + (system.sizeRate * 100.0F) + "%", x, y + 3.1F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("Is Violent: " + system.isViolent, x, y + 3.2F, z, 1, 10, 10, playerViewY, 1.0F);
					renderLivingLabel("UUID: " + system.getUUID(), x, y + 3.3F, z, 1, 10, 10, playerViewY, 1.0F);
					String stage = radar.system.getName();
					if (system.isDying)
						stage += "  (Dying)";
					renderLivingLabel(stage, x, y + 3.4F, z, 1, 10, 10, playerViewY, 1.0F);
				}
				renderLivingLabel(" Radar Tier " + radar.getTier() + " (R:" + radar.pingRange + ")", x, y + 3.5F, z, 1, 10, 10, playerViewY, 1.0F);
			}
		}

		BlockPos pos = radar.getPos();
		double now = radar.getWorld().getTotalWorldTime() + var8;
		double plate = (radar.renderRange - 0.5D) * 2.0D;
		boolean upgrade = RadarForecast.hasUpgrade(radar.getWorld(), pos);
		if(radar.radarMode != 0) {
			long scanId = (long) (now / Math.max(1, radar.pingRate));
			if(radar.radarMode == 1) {
				RadarReflectivity.render(radar, x, y, z, scanId, now);
				renderLivingLabel("Reflectivity (dBZ) - " + (int) radar.pingRange + " blocks", x, y + 1.9F, z, 1, 150, 10, playerViewY, 1.0F);
			} else if(radar.radarMode == 2) {
				RadarVelocity.render(radar, x, y, z, scanId, now);
				renderLivingLabel("\u00A7fVelocity (m/s) \u00A77- " + (int) radar.pingRange + " blocks", x, y + 1.9F, z, 1, 150, 10, playerViewY, 1.0F);
				renderLivingLabel("\u00A7aToward \u00A77/ \u00A7cAway", x, y + 2.0F, z, 1, 90, 10, playerViewY, 1.0F);
				renderVelocityMarkers(radar, x, y, z, playerViewY);
			} else {
				RadarCorrelation.render(radar, x, y, z, scanId, now);
				renderLivingLabel("\u00A7fCorrelation (CC) \u00A77- " + (int) radar.pingRange + " blocks", x, y + 1.9F, z, 1, 150, 10, playerViewY, 1.0F);
				renderLivingLabel("\u00A7dUniform \u00A77/ \u00A79Debris", x, y + 2.0F, z, 1, 90, 10, playerViewY, 1.0F);
				renderCorrelationMarkers(radar, x, y, z, playerViewY);
			}
			RadarReflectivity.drawSweep(radar, x, y, z, now);
			if(upgrade) {
				renderForecasts(radar, x, y, z, plate, playerViewY, 1.0F);
			}
			return;
		}

		radar.systems.forEach(so ->
		{
			GlStateManager.pushMatrix();
			Vec3 posRenderOffset = so.pos.copy();
			posRenderOffset.posX -= pos.getX();
			posRenderOffset.posZ -= pos.getZ();	
			posRenderOffset.posX /= radar.pingRange;
			posRenderOffset.posZ /= radar.pingRange;
			posRenderOffset.posX *= radar.renderRange - 0.5D;
			posRenderOffset.posZ *= radar.renderRange - 0.5D;
			GlStateManager.translate(posRenderOffset.posX, 0, posRenderOffset.posZ);
			if (radar.showRating)
			{
				FontRenderer font = Minecraft.getMinecraft().getRenderManager().getFontRenderer();
				renderLivingLabel(so.type == 0 && !ConfigFront.ShowFrontsOnRadar ? "" : so.typeName, x, y + (so.type == 0 ? 1.54F : 1.5F), z, 1, font.getStringWidth(so.typeName), 5, playerViewY, radar.renderAlpha);
			}
			
			if (so.type == 1 || so.type == 2)
			{
				switch(so.stage)
				{
					case 0:
						renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha * 0.5F, ParticleRegistry.radarIconCloud);
						break;
					case 1:
						if (so.isRaining)
							if (so.name.toLowerCase().contains("snowstorm"))
								renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconSnow);
							else
								renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconRain);
						else
							renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconCloud);
						break;
					case 2:
						renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconLightning);
						break;
					case 3:
						renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconLightning);
						renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconWind);
						break;
					default:
						if (so.type == 1)
							renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconTornado);
						else
							renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconCyclone);
				}
				
				if (so.isHailing)
					renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconHail);
				
				if (ConfigMisc.debug_mode_radar && radar.system != null && so.uuid.equals(radar.system.getUUID()))
					renderLivingLabel("\u00A76\u00A7l|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
				else
				{
					if (so.stage == Stage.NORMAL.getStage())
						renderLivingLabel("\u00A77|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha * 0.35F);
					else if (so.isDying)
						renderLivingLabel("\u00A74|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
					else
						renderLivingLabel("\u00A72|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
				}
			}
			else if (so.type == 0 && ConfigFront.ShowFrontsOnRadar)
			{
				int type = so.name.toLowerCase().contains("stationary") ? 0 : so.name.toLowerCase().contains("warm") ? 2 : so.name.toLowerCase().contains("cold") ? 1 : 3;
				renderIconNew(x, y + 1.12F, z, (int)(64 * radar.renderRange), (int)(64 * radar.renderRange), 90.0F, 0.0F, so.angle, radar.renderAlpha, type == 0 ? ParticleRegistry.radarIconStationaryFront : type == 1 ? ParticleRegistry.radarIconColdFront : type == 2 ? ParticleRegistry.radarIconWarmFront : ParticleRegistry.radarIconOccludedFront);
				if (!so.isDying)
					renderLivingLabel("\u00A72\u00A7l|", x, y + 1.22F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
				else
					renderLivingLabel("\u00A74\u00A7l|", x, y + 1.22F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
			}
			else if (so.type > 0)
			{
				renderIconNew(x, y + 1.4F, z, 16, 16, 0.0F, playerViewY, 0.0F, radar.renderAlpha, ParticleRegistry.radarIconSandstorm);
				if (!so.isDying)
					renderLivingLabel('2' + "|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
				else
					renderLivingLabel('4' + "|", x, y + 1.2F, z, 1, 5, 5, playerViewY, radar.renderAlpha);
			}
			
			GlStateManager.translate(-posRenderOffset.posX, 0, -posRenderOffset.posZ);
			GlStateManager.popMatrix();
		});

		/*
		// Uncomment this to enable the cone in Logo/Normal mode. It's disabled by default because it looks ugly
		if(upgrade && radar.renderAlpha > 0.02F)
			renderForecasts(radar, x, y, z, plate, playerViewY, radar.renderAlpha);
		*/
		RadarReflectivity.drawSweep(radar, x, y, z, now);
	}

	private void renderForecasts(TileRadar radar, double x, double y, double z, double plate, float playerViewY, float alpha)
	{
		double range = Math.max(64.0D, radar.pingRange);
		double half = range / 2.0D;
		BlockPos pos = radar.getPos();
		List<StormObject> storms = RadarReflectivity.storms();
		FontRenderer font = Minecraft.getMinecraft().getRenderManager().getFontRenderer();

		RadarForecast.alphaMul = alpha;
		for(int i = 0; i < storms.size(); i++) {
			StormObject so = storms.get(i);
			if(!RadarForecast.isTracked(so)) continue;
			double offX = so.pos.posX - pos.getX();
			double offZ = so.pos.posZ - pos.getZ();
			if(Math.abs(offX) > half || Math.abs(offZ) > half) continue;
			double mx = so.motion.posX;
			double mz = so.motion.posZ;
			RadarForecast.drawCone(x, y, z, mx, mz, offX, offZ, range, plate);
			double speed = RadarForecast.speed(mx, mz);
			double length = RadarForecast.trackLength(speed, range);
			double tipX = offX;
			double tipZ = offZ;

			if(speed > 0.002D)
			{
				tipX += mx / speed * length;
				tipZ += mz / speed * length;
			}

			double scale = plate / range;
			double px = Math.max(-plate / 2.0D, Math.min(plate / 2.0D, tipX)) * scale;
			double pz = Math.max(-plate / 2.0D, Math.min(plate / 2.0D, tipZ)) * scale;
			GlStateManager.pushMatrix();
			GlStateManager.translate(px, 0.0D, pz);
			String heading = RadarForecast.heading(mx, mz);
			renderLivingLabel("\u00A7f" + heading, x, y + 1.45F, z, 1, font.getStringWidth(heading), 5, playerViewY, alpha);
			String eta = RadarForecast.etaText(mx, mz, offX, offZ);
			if(eta != null)
				renderLivingLabel("\u00A7c" + eta, x, y + 1.35F, z, 1, font.getStringWidth(eta), 5, playerViewY, alpha);
			GlStateManager.popMatrix();
		}
		RadarForecast.alphaMul = 1.0F;
	}
	
	private void renderVelocityMarkers(TileRadar radar, double x, double y, double z, float playerViewY)
	{
		List<RadarVelocity.Marker> marks = RadarVelocity.markers(radar.getPos());
		if(marks.isEmpty()) return;
		FontRenderer font = Minecraft.getMinecraft().getRenderManager().getFontRenderer();
		BlockPos pos = radar.getPos();
		double scale = (radar.renderRange - 0.5D) / radar.pingRange;
		for(int i = 0; i < marks.size(); i++) {
			RadarVelocity.Marker mark = marks.get(i);
			double ox = (mark.wx - pos.getX()) * scale;
			double oz = (mark.wz - pos.getZ()) * scale;
			// To demonstrate the shape
			// String tag = (mark.tornadic ? "\u00A7cTVS " + RadarReflectivity.variantName(mark.variant) + " " : "\u00A76MESO ") + (int) mark.shear + " m/s";
			String tag = (mark.tornadic ? "\u00A7cTVS " : "\u00A76MESO ") + (int) mark.shear + " m/s";
			GlStateManager.pushMatrix();
			GlStateManager.translate(ox, 0.0D, oz);
			renderLivingLabel(tag, x, y + 1.5F, z, 1, font.getStringWidth(tag), 5, playerViewY, 1.0F);
			GlStateManager.translate(-ox, 0.0D, -oz);
			GlStateManager.popMatrix();
		}
	}

	private void renderCorrelationMarkers(TileRadar radar, double x, double y, double z, float playerViewY) {
		List<RadarCorrelation.Marker> marks = RadarCorrelation.markers(radar.getPos());
		if(marks.isEmpty()) return;
		FontRenderer font = Minecraft.getMinecraft().getRenderManager().getFontRenderer();
		BlockPos pos = radar.getPos();
		double scale = (radar.renderRange - 0.5D) / radar.pingRange;
		for(int i = 0; i < marks.size(); i++) {
			RadarCorrelation.Marker mark = marks.get(i);
			double ox = (mark.wx - pos.getX()) * scale;
			double oz = (mark.wz - pos.getZ()) * scale;
			String tag = "\u00A79TDS \u00A7f" + String.format("%.2f", mark.cc);
			GlStateManager.pushMatrix();
			GlStateManager.translate(ox, 0.0D, oz);
			renderLivingLabel(tag, x, y + 1.5F, z, 1, font.getStringWidth(tag), 5, playerViewY, 1.0F);
			GlStateManager.translate(-ox, 0.0D, -oz);
			GlStateManager.popMatrix();
		}
	}

	protected void renderLivingLabel(String par2Str, double par3, double par5, double par7, int par9, float angle, float alpha)
	{
		renderLivingLabel(par2Str, par3, par5, par7, par9, 200, 80, angle, alpha);
	}

	protected void renderLivingLabel(String par2Str, double par3, double par5, double par7, int par9, int width, int height, float angle, float alpha)
	{
		int hexAlpha = (int) (255 * alpha) << 24, c1 = 0xFFFFFF;
		c1 += hexAlpha;
		int borderSize = 2;

		GlStateManager.disableCull();
		GlStateManager.disableTexture2D();
		
		FontRenderer var11 = Minecraft.getMinecraft().getRenderManager().getFontRenderer();
		float var12 = 0.6F;
		float var13 = 0.016666668F * var12;
		GlStateManager.pushMatrix();
		GlStateManager.translate(par3 + 0.5F, par5, par7 + 0.5F);
		GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(-angle, 0.0F, 1.0F, 0.0F);
		GlStateManager.scale(-var13, -var13, var13);
		GlStateManager.disableLighting();
		if (par9 == 0)
		{
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			Tessellator var14 = Tessellator.getInstance();
			BufferBuilder worldrenderer = var14.getBuffer();
			byte var15 = 0;
			worldrenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
			worldrenderer.color(0.0F, 0.0F, 0.0F, 0.25F).pos((double)(-width / 2 - borderSize), (double)(-borderSize + var15), 0.0D).endVertex();
			worldrenderer.color(0.0F, 0.0F, 0.0F, 0.25F).pos((double)(-width / 2 - borderSize), (double)(height + var15), 0.0D).endVertex();
			worldrenderer.color(0.0F, 0.0F, 0.0F, 0.25F).pos((double)(width / 2 + borderSize), (double)(height + var15), 0.0D).endVertex();
			worldrenderer.color(0.0F, 0.0F, 0.0F, 0.25F).pos((double)(width / 2 + borderSize), (double)(-borderSize + var15), 0.0D).endVertex();
			var14.draw();
		}
		GlStateManager.enableTexture2D();
		var11.drawString(par2Str, -width/2+borderSize, 0, c1);
		GlStateManager.enableLighting();
		GlStateManager.enableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
		GlStateManager.popMatrix();
		GlStateManager.enableCull();
	}
	
	public void renderIconNew(double x, double y, double z, int width, int height, float angleX, float angleY, float angleZ, float alpha, TextureAtlasSprite parIcon) {
		float f6 = parIcon.getMinU();
		float f7 = parIcon.getMaxU();
		float f9 = parIcon.getMinV();
		float f8 = parIcon.getMaxV();
		float var12 = 0.6F;
		float var13 = 0.016666668F * var12;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float)x + 0.5F, (float)y, (float)z + 0.5F);
		GlStateManager.glNormal3f(0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(angleX, 1.0F, 0.0F, 0.0F);
		GlStateManager.rotate(-angleY, 0.0F, 1.0F, 0.0F);
		GlStateManager.rotate(angleZ, 0.0F, 0.0F, 1.0F);
		GlStateManager.scale(-var13, -var13, var13);
		int borderSize = 2;
		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder worldrenderer = tessellator.getBuffer();
		GlStateManager.disableFog();
		this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
		worldrenderer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
		float r = 1F, g = 1F, b = 1F;
		worldrenderer.pos((double)(-width / 2 - borderSize), (double)(-borderSize), 0.0D).tex(f6, f9).color(r, g, b, alpha).endVertex();
		worldrenderer.pos((double)(-width / 2 - borderSize), (double)(height), 0.0D).tex(f6, f8).color(r, g, b, alpha).endVertex();
		worldrenderer.pos((double)(width / 2 + borderSize), (double)(height), 0.0D).tex(f7, f8).color(r, g, b, alpha).endVertex();
		worldrenderer.pos((double)(width / 2 + borderSize), (double)(-borderSize), 0.0D).tex(f7, f9).color(r, g, b, alpha).endVertex();
		tessellator.draw();
		GlStateManager.popMatrix();
	}
}