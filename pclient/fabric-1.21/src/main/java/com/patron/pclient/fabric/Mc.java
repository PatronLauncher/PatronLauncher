package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;

/** Sürümler arasında yalnızca adı ya da biçimi değişen küçük oyun erişimleri; farklar tek yerde. */
public final class Mc {
	private Mc() {}

	public static Item item(Identifier id) {
		//#if MC >= 1.21.2
		return BuiltInRegistries.ITEM.getValue(id);
		//#else
		//$ return BuiltInRegistries.ITEM.get(id);
		//#endif
	}

	public static Optional<? extends Holder<MobEffect>> effect(Identifier id) {
		//#if MC >= 1.21.2
		return BuiltInRegistries.MOB_EFFECT.get(id);
		//#else
		//$ return BuiltInRegistries.MOB_EFFECT.getHolder(id);
		//#endif
	}

	/** Pikseli ARGB olarak yazar (1.21.2 öncesi NativeImage ABGR bekler). */
	public static void setArgb(NativeImage img, int x, int y, int argb) {
		//#if MC >= 1.21.2
		img.setPixel(x, y, argb);
		//#else
		//$ img.setPixelRGBA(x, y, swapRedBlue(argb));
		//#endif
	}

	/** Harita rengi ARGB olarak. */
	public static int mapColor(MapColor color, MapColor.Brightness brightness) {
		//#if MC >= 1.21.2
		return color.calculateARGBColor(brightness);
		//#else
		//$ return swapRedBlue(color.calculateRGBColor(brightness));
		//#endif
	}

	/** ARGB ↔ ABGR. */
	static int swapRedBlue(int c) {
		return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
	}

	public static int minY(Level level) {
		//#if MC >= 1.21.2
		return level.getMinY();
		//#else
		//$ return level.getMinBuildHeight();
		//#endif
	}

	/** Paket korumasının boyut ölçümü için örnek player_position paketi. */
	public static ClientboundPlayerPositionPacket samplePosition(int teleportId) {
		//#if MC >= 1.21.2
		return new ClientboundPlayerPositionPacket(teleportId,
			new net.minecraft.world.entity.PositionMoveRotation(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO, 0f, 0f), java.util.Set.of());
		//#else
		//$ return new ClientboundPlayerPositionPacket(0, 0, 0, 0f, 0f, java.util.Set.of(), teleportId);
		//#endif
	}
}
