package dev.skinchanger.mixin;

import dev.skinchanger.SkinOverride;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {

	/** Solo el jugador local (tú) recibe la skin personalizada; el resto del mundo no cambia. */
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void skinchanger$overrideSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		if ((Object) this != Minecraft.getInstance().player) return;
		PlayerSkin custom = SkinOverride.override(cir.getReturnValue());
		if (custom != null) cir.setReturnValue(custom);
	}
}
