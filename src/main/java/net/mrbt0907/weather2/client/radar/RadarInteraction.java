package net.mrbt0907.weather2.client.radar;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.mrbt0907.weather2.Weather2;
import net.mrbt0907.weather2.block.tile.TileRadar;

@Mod.EventBusSubscriber(value = Side.CLIENT, modid = Weather2.MODID)
public class RadarInteraction {
	private static long lastToggle = 0L;
	@SubscribeEvent
	public static void onRightClickBlock(RightClickBlock event) {
		World world = event.getWorld();
		if(world == null || !world.isRemote) return;
		TileEntity tile = world.getTileEntity(event.getPos());
		if(!(tile instanceof TileRadar)) return;
		TileRadar radar = (TileRadar) tile;
		if(radar.getTier() < 1) return;
		long now = System.currentTimeMillis();
		if(now - lastToggle < 400L) return;
		lastToggle = now;
		int modes = radar.getTier() >= 2 ? 3 : 2;
		boolean back = event.getEntityPlayer() != null && event.getEntityPlayer().isSneaking();
		radar.radarMode = (radar.radarMode + (back ? modes - 1 : 1)) % modes;
		radar.markDirty();
		String[] names = {"Logo", "Reflectivity (dBZ)", "Velocity (m/s)"};
		if(event.getEntityPlayer() != null) {
			event.getEntityPlayer().sendMessage(new TextComponentString("Radar mode: " + names[radar.radarMode]));
		}
	}
}