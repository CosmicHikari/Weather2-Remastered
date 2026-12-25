package net.mrbt0907.weather2.mixin.injection;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundManager;
import net.minecraftforge.common.MinecraftForge;
import net.mrbt0907.weather2.api.event.StopSoundEvent;

@Mixin(SoundManager.class)
public class MixinSoundManager
{
	@Shadow
	private boolean loaded;
	
	@Shadow
	private Map<ISound, String> invPlayingSounds;
	@Shadow
	private Map<String, ISound> playingSounds;

	@Inject(
		method = "updateAllSounds()V",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;",
			shift = At.Shift.AFTER
		),
		locals = LocalCapture.CAPTURE_FAILEXCEPTION
	)
	private void onUpdateAllSoundsRemove(CallbackInfo ci, java.util.Iterator<?> iterator, Map.Entry<String, ISound> entry, String soundId, ISound isound)
	{
		if (isound != null && !invPlayingSounds.containsKey(isound))
		{
			MinecraftForge.EVENT_BUS.post(new StopSoundEvent((SoundManager)(Object)this, isound));
		}
	}
	
	@Inject(method = "stopSound(Lnet/minecraft/client/audio/ISound;)V", at = @At("HEAD"))
	public void stopSound(ISound sound, CallbackInfo callback)
	{
		if (loaded && invPlayingSounds.get(sound) != null)
			MinecraftForge.EVENT_BUS.post(new StopSoundEvent((SoundManager)(Object)this, sound));
	}
	
	@Inject(method = "stopAllSounds()V", at = @At("HEAD"))
	public void stopAllSounds(CallbackInfo callback)
	{
		if (loaded)
			playingSounds.forEach((id, sound) -> MinecraftForge.EVENT_BUS.post(new StopSoundEvent((SoundManager)(Object)this, sound)));
	}
}
