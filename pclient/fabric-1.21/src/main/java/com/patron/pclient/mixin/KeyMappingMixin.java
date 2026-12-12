//#if MC < 1.15
//$ package com.patron.pclient.mixin;
//$
//$ import com.mojang.blaze3d.platform.InputConstants;
//$ import com.patron.pclient.fabric.Crouch114;
//$ import java.util.Map;
//$ import net.minecraft.client.KeyMapping;
//$ import net.minecraft.client.Minecraft;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.Shadow;
//$ import org.spongepowered.asm.mixin.injection.At;
//$ import org.spongepowered.asm.mixin.injection.Inject;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$
//$ /** "Eğilme: Aç/Kapat" 1.15'te geldi; öncesinde eğilme tuşunun basılı sayılıp sayılmadığını Crouch114 belirler. */
//$ @Mixin(KeyMapping.class)
//$ public abstract class KeyMappingMixin {
//$ 	@Shadow private static Map<InputConstants.Key, KeyMapping> MAP;
//$ 	@Shadow private boolean isDown;
//$
//$ 	/** Basılı tutarken gelen tekrarlar sayılmaz: yalnızca bırakılmışken basış. */
//$ 	@Inject(method = "set", at = @At("HEAD"))
//$ 	private static void pclient$crouchPressed(InputConstants.Key key, boolean down, CallbackInfo ci) {
//$ 		Minecraft mc = Minecraft.getInstance();
//$ 		if (!down || mc == null || mc.options == null || mc.screen != null) return;
//$ 		KeyMapping pressed = MAP.get(key);
//$ 		if (pressed == mc.options.keySneak && !((KeyMappingMixin) (Object) pressed).isDown) Crouch114.pressed();
//$ 	}
//$
//$ 	@Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
//$ 	private void pclient$toggleCrouch(CallbackInfoReturnable<Boolean> cir) {
//$ 		Minecraft mc = Minecraft.getInstance();
//$ 		if (Crouch114.toggle && mc != null && mc.options != null && (Object) this == mc.options.keySneak) cir.setReturnValue(Crouch114.down());
//$ 	}
//$ }
//#endif
