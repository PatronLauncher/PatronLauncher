//#if MC < 1.19
//$ package com.patron.pclient.mixin;
//$
//$ import net.minecraft.client.Minecraft;
//#if MC >= 1.16
//$ import net.minecraft.client.gui.screens.worldselection.WorldPreset;
//#endif
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.gen.Accessor;
//$
//$ /** 1.19 öncesinde gizli kalan iki değer: son saniyenin kare hızı ve düz dünya türü. */
//$ public final class Legacy118Accessors {
//$ 	private Legacy118Accessors() {}
//$
//$ 	@Mixin(Minecraft.class)
//$ 	public interface Fps {
//$ 		@Accessor("fps") static int pclient$fps() { throw new AssertionError(); }
//$ 	}
//$
//#if MC >= 1.16
//$ 	@Mixin(WorldPreset.class)
//$ 	public interface Presets {
//$ 		@Accessor("FLAT") static WorldPreset pclient$flat() { throw new AssertionError(); }
//$
//$ 		// 1.18 öncesinde "geniş biyomlar" da gizli (1.18.2'de açık; tek yol için hep erişimciyle).
//$ 		@Accessor("LARGE_BIOMES") static WorldPreset pclient$large() { throw new AssertionError(); }
//$ 	}
//#endif
//$ }
//#endif
