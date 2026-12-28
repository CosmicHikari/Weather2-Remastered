package net.mrbt0907.weather2.block.tile;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.api.weather.IWeatherDetectable;
import net.mrbt0907.weather2.api.weather.WeatherEnum.Type;
import net.mrbt0907.weather2.client.event.ClientTickHandler;
import net.mrbt0907.weather2.client.gui.elements.GuiRadarObject;
import net.mrbt0907.weather2.client.weather.WeatherManagerClient;
import net.mrbt0907.weather2.config.ConfigMisc;
import net.mrbt0907.weather2.config.ConfigStorm;
import net.mrbt0907.weather2.util.Maths;
import net.mrbt0907.weather2.util.Maths.Vec3;
import net.mrbt0907.weather2.weather.storm.FrontObject;
import net.mrbt0907.weather2.weather.storm.WeatherObject;

public class TileRadar extends TileEntity implements ITickable
{
	//Radar Settings
	private int tier = 0;
	private int pingLength = 60;
	private int pingMaxLength = 60;
	
	public int pingRate = 200;
	public double pingRange = 1024.0D;
	public int showType = 0;
	public boolean showRating = false;
	public boolean showEF = false;
	public boolean showDirection = false;
	public boolean showWindSpeed = false;
	public boolean liveRadar = false;
	public int radarMode = 0;
	
	//Render Variables
	public float fadeRate = 0.05F;
	public float renderAlpha = 1.0F;
	public float renderRange = 2.0F;
	
	//Other Variables
	public float smoothAngle = 0;
	public float smoothSpeed = 0;
	public float smoothAngleRotationalVel = 0;
	public float smoothAngleRotationalVelAccel = 0;
	public float smoothAngleAdj = 0.1F;
	public float smoothSpeedAdj = 0.1F;
	
	public IWeatherDetectable system = null;
	public List<GuiRadarObject> systems = new ArrayList<>();
	
	public TileRadar() {
		refresh();
	}
	
	public TileRadar(int tier)
	{
		this.tier = tier;
		refresh();
	}
	
	@Override
    public void update()
    {
    	if (world.isRemote)
    		tickClient();
    }

	public int getTier()
	{
		return tier;
	}
	
	private void refresh()
	{
		showEF = ConfigStorm.enable_ef_scale ? true : tier > 1;
		
		switch(tier)
		{
			case 1:
				pingRate = 150;
				pingRange = ConfigMisc.doppler_radar_range;
				renderRange = 2.0F;
				liveRadar = true;
				showRating = true;
				showDirection = true;
				showWindSpeed = true;
				liveRadar = true;
				break;
			case 2:
				pingRate = 100;
				pingRange = ConfigMisc.pulse_doppler_radar_range;
				renderRange = 3.0F;
				liveRadar = true;
				showRating = true;
				showDirection = false;
				showWindSpeed = false;
				liveRadar = false;
				break;
			default:
				pingRate = 200;
				pingRange = ConfigMisc.radar_range;
				renderRange = 1.0F;
				liveRadar = false;
				showType = 0;
				showRating = false;
				showDirection = false;
				showWindSpeed = false;
				liveRadar = false;
		}
	}
	
	@SideOnly(Side.CLIENT)
	public void tickClient()
	{
		if (world != null && world.getTotalWorldTime() % pingRate == 0)
		{
			WeatherManagerClient wm = ClientTickHandler.weatherManager;
			if (wm == null) return;

			boolean debug = ConfigMisc.debug_mode_radar;
			Vec3 radarPos = new Vec3(getPos().getX(), getPos().getY(), getPos().getZ());

			if (debug)
			{
				WeatherObject closest = wm.getClosestWeather(radarPos, pingRange);
				this.system = (closest == null || closest.isDead ? null : closest);
			}
			else
			{
				this.system = null;
			}

			systems.clear();
			double rangeSq = pingRange * pingRange;
			for (FrontObject front : wm.getFronts())
			{
				if (front == null) continue;

				if (!front.isGlobal())
				{
					if (Maths.distanceSq(radarPos.posX, radarPos.posY, radarPos.posZ, front.pos.posX, radarPos.posY, front.pos.posZ) <= pingRange)
					{
						systems.add(new GuiRadarObject(front));
						front.getWeatherObjects().forEach(so -> {
							if (so != null && (debug || !so.type.equals(Type.CLOUD)) && Maths.distanceSq(radarPos.posX, radarPos.posY, radarPos.posZ, so.pos.posX, radarPos.posY, so.pos.posZ) <= pingRange)
								systems.add(new GuiRadarObject(so));
						});
					}
				}
				else
				{
					front.getWeatherObjects().forEach(so -> {
						if (so != null && (debug || !so.type.equals(Type.CLOUD)) && Maths.distanceSq(radarPos.posX, radarPos.posY, radarPos.posZ, so.pos.posX, radarPos.posY, radarPos.posZ) <= pingRange)
							systems.add(new GuiRadarObject(so));
					});
				}
			}

			pingLength = pingMaxLength;
			renderAlpha = 1.0F;
		}

		if (pingLength == 0 && renderAlpha > 0.1F)
			renderAlpha -= fadeRate;

		if (pingLength > 0)
			pingLength--;
	}
	
	@SideOnly(Side.CLIENT)
	public double getPingRange(int tier)
	{
		return tier == 1 ? ConfigMisc.doppler_radar_range : tier == 2 ? ConfigMisc.pulse_doppler_radar_range : ConfigMisc.radar_range;
	}
	
    public NBTTagCompound writeToNBT(NBTTagCompound tag)
    {
    	tag = super.writeToNBT(tag);
    	tag.setInteger("tier", tier);
    	tag.setInteger("radarMode", radarMode);
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag)
    {
        super.readFromNBT(tag);
        if (tag.hasKey("tier"))
        {
        	tier = tag.getInteger("tier");
        	fadeRate = tier == 0 ? 0.0035F : tier == 1 ? 0.001F : 0.0005F;
        }
        refresh();
        radarMode = tag.getInteger("radarMode");
    }

	@Override
	public NBTTagCompound getUpdateTag() {
		return this.writeToNBT(new NBTTagCompound());
	}

	@Override
	public void handleUpdateTag(NBTTagCompound tag) {
		this.readFromNBT(tag);
	}

	@Override
	public SPacketUpdateTileEntity getUpdatePacket() {
		return new SPacketUpdateTileEntity(this.pos, 1, this.getUpdateTag());
	}

	@Override
	public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity ptk) {
		this.readFromNBT(ptk.getNbtCompound());
	}

	@Override
	public boolean shouldRenderInPass(int pass) {
		return pass == 1;
	}
}