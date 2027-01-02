package net.mrbt0907.weather2.block.tile;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.mrbt0907.weather2.block.BlockSiren;
import net.mrbt0907.weather2.client.sound.MovingSoundEX;
import net.mrbt0907.weather2.client.sound.SoundHandler;
import net.mrbt0907.weather2.config.ConfigVolume;
import net.mrbt0907.weather2.entity.AI.EntityAITakeCover;
import net.mrbt0907.weather2.registry.BlockRegistry;
import net.mrbt0907.weather2.registry.SoundRegistry;

public class TileEntityTSirenManual extends TileEntity implements ITickable
{
    private MovingSoundEX sound;
    
    @Override
    public void update()
    {
    	int meta = BlockRegistry.emergency_siren.getMetaFromState(this.world.getBlockState(this.getPos()));
    	
    	if (BlockSiren.isEnabled(meta))
    	{
            if (world.isRemote)
                tickClient();
            else
            	tickAlert();
    	}
    	else
    	{
    		if (world.isRemote && sound != null)
    		{
	    		sound.setDone();
	    		sound = null;
    		}
    	}
    }
    
    @SideOnly(Side.CLIENT)
    public void tickClient()
    {
        if (sound == null || sound.isDonePlaying() || !SoundHandler.contains(SoundRegistry.siren, 2))
            sound = SoundHandler.playMovingSound(getPos(), SoundRegistry.siren, SoundCategory.RECORDS, 2, ConfigVolume.sirens, 1.0F, 356.0D);
            if(sound != null) sound.setRepeat(true);
    }
    
    private void tickAlert() {
		if(!world.isRemote && world.getTotalWorldTime() % 5L == 0L) {
			double rangeSq = 64.0D * 64.0D;
			List<Entity> entities = new ArrayList<Entity>(world.loadedEntityList);
			for (Entity entity : entities) {
                if(entity instanceof EntityLiving && entity.getDistanceSq(pos) < rangeSq) {
                    ((EntityLiving)entity).tasks.taskEntries.forEach(task -> {
						if (task.action instanceof EntityAITakeCover) {
                            ((EntityAITakeCover)task.action).alert(EntityAITakeCover.ALERT_DURATION);
                        }
					});
                }	
            }
		}
	}
    
    @Override
    public void invalidate()
    {
        super.invalidate();
        if (world != null && world.isRemote && sound != null)
        {
            sound.setDone();
            sound = null;
        }
    }
    
    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState)
    {
    	return oldState.getBlock() != newState.getBlock();
    }
}
