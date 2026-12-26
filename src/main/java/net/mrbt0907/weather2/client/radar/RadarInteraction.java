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
	private static final String[] NAMES = {"Logo", "Reflectivity (dBZ)", "Velocity (m/s)", "Correlation (CC)"};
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
		boolean back = event.getEntityPlayer() != null && event.getEntityPlayer().isSneaking();
		radar.radarMode = nextMode(radar.radarMode, back, radar.getTier());
		radar.markDirty();
		if(event.getEntityPlayer() != null) {
			event.getEntityPlayer().sendMessage(new TextComponentString("\u00A7bRadar mode: \u00A7f" + NAMES[radar.radarMode]));
		}
	}

	/**Mode 1 requires Doppler. Modes 2 and 3 require pulsed Doppler, since both the velocity and dual-polarization data come from a pulsed radar*/
	private static int nextMode(int current, boolean back, int tier) {
		int step = back ? 3 : 1;
		int next = current;
		for(int i = 0; i < 4; i++) {
			next = (next + step) % 4;
			if(next >= 1 && tier < 1) continue;
			if(next >= 2 && tier < 2) continue;
			return next;
		}
		return 0;
	}
}