package com.patron.pclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Görüş açısı (dünya noktasını ekrana yansıtmak için; 1.21.11'de kamera matrisi vermez). */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	// 1.21.2 öncesi görüş açısı double döner.
	//#if MC >= 1.21.2
	@Invoker("getFov") float pclient$fov(Camera camera, float partialTick, boolean useFovSetting);
	//#else
	//$ @Invoker("getFov") double pclient$fov(Camera camera, float partialTick, boolean useFovSetting);
	//#endif
}
