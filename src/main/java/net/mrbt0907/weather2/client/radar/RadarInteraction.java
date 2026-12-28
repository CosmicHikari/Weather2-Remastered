package net.mrbt0907.weather2.client.radar;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.mrbt0907.weather2.Weather2;
import net.mrbt0907.weather2.block.tile.TileRadar;

@Mod.EventBusSubscriber(modid = Weather2.MODID)
public class RadarInteraction {
	private static final String[] NAMES = {"Logo", "Reflectivity (dBZ)", "Velocity (m/s)", "Correlation (CC)"};
	private static long lastToggle = 0L;
	@SubscribeEvent
	public static void onRightClickBlock(RightClickBlock event) {
		if(event.getHand() != EnumHand.MAIN_HAND) return;
		World world = event.getWorld();
		if(world == null) return;
		TileEntity tile = world.getTileEntity(event.getPos());
		if(!(tile instanceof TileRadar)) return;
		TileRadar radar = (TileRadar) tile;
		if(radar.getTier() < 1) return;
		boolean back = event.getEntityPlayer() != null && event.getEntityPlayer().isSneaking();
		int newMode = nextMode(radar.radarMode, back, radar.getTier());
		if(!world.isRemote) {
			radar.radarMode = newMode;
			radar.markDirty();
			IBlockState state = world.getBlockState(event.getPos());
			world.notifyBlockUpdate(event.getPos(), state, state, 3);
		} else if (event.getEntityPlayer() != null) {
			radar.radarMode = newMode;
			event.getEntityPlayer().sendMessage(new TextComponentString("Radar mode: " + NAMES[newMode]));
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