package me.bewf.luceat.client.mixin;

import me.bewf.luceat.client.sky.CloudSky;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {
	@Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true, require = 0)
	private void luceat$rainBelowClouds(float partial, CallbackInfoReturnable<Float> info) {
		if ((Object) this instanceof ClientLevel) {
			info.setReturnValue(info.getReturnValue() * CloudSky.rainFactor());
		}
	}
}
