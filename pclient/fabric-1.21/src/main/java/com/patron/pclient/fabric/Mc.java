package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Optional;
//#if MC >= 1.18.2
import net.minecraft.core.Holder;
//#endif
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

	/** "ad:yol" biçiminden kimlik (1.21 öncesinde yalnızca kurucu vardı). */
	public static Identifier id(String id) {
		//#if MC >= 1.21
		return Identifier.parse(id);
		//#else
		//$ return new Identifier(id);
		//#endif
	}

	public static Identifier id(String namespace, String path) {
		//#if MC >= 1.21
		return Identifier.fromNamespaceAndPath(namespace, path);
		//#else
		//$ return new Identifier(namespace, path);
		//#endif
	}

	/** Son saniyenin kare hızı (1.19 öncesinde yalnızca gizli statik alan). */
	public static int fps() {
		//#if MC >= 1.19
		return net.minecraft.client.Minecraft.getInstance().getFps();
		//#else
		//$ return com.patron.pclient.mixin.Legacy118Accessors.Fps.pclient$fps();
		//#endif
	}

	public static net.minecraft.world.level.block.Block block(Identifier id) {
		//#if MC >= 1.21.2
		return BuiltInRegistries.BLOCK.getValue(id);
		//#else
		//$ return BuiltInRegistries.BLOCK.get(id);
		//#endif
	}

	public static Item item(Identifier id) {
		//#if MC >= 1.21.2
		return BuiltInRegistries.ITEM.getValue(id);
		//#else
		//$ return BuiltInRegistries.ITEM.get(id);
		//#endif
	}

	/** İksir etkisi: 1.20.5'ten beri Holder, öncesinde etkinin kendisi (çağıranlar ikisiyle de çalışır). */
	//#if MC >= 1.20.5
	public static Optional<? extends Holder<MobEffect>> effect(Identifier id) {
		//#if MC >= 1.21.2
		return BuiltInRegistries.MOB_EFFECT.get(id);
		//#else
		//$ return BuiltInRegistries.MOB_EFFECT.getHolder(id);
		//#endif
	}
	//#else
	//$ public static Optional<MobEffect> effect(Identifier id) {
	//$ 	return BuiltInRegistries.MOB_EFFECT.getOptional(id);
	//$ }
	//#endif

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
		//#elif MC >= 1.18
		//$ return swapRedBlue(color.calculateRGBColor(brightness));
		//#else
		//$ return swapRedBlue(color.calculateRGBColor(brightness.id));
		//#endif
	}

	//#if MC < 1.18
	//$ /** 1.18 öncesi harita parlaklığı (calculateRGBColor'ın sayı bağımsız değişkeni). */
	//$ public enum Brightness {
	//$ 	LOW(0), NORMAL(1), HIGH(2), LOWEST(3);
	//$
	//$ 	final int id;
	//$
	//$ 	Brightness(int id) { this.id = id; }
	//$ }
	//#endif

	//#if MC < 1.21.2
	//$ /** ARGB ↔ ABGR. */
	//$ static int swapRedBlue(int c) {
	//$ 	return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
	//$ }
	//#endif

	//#if MC < 1.15
	//$ /** Pencerenin bulunduğu ekranın yenileme hızı (1.15 öncesi Window bunu vermez). */
	//$ public static int refreshRate() {
	//$ 	long monitor = org.lwjgl.glfw.GLFW.glfwGetPrimaryMonitor();
	//$ 	var mode = monitor == 0 ? null : org.lwjgl.glfw.GLFW.glfwGetVideoMode(monitor);
	//$ 	return mode == null ? 60 : mode.refreshRate();
	//$ }
	//#endif

	//#if MC < 1.15
	//$ /** Oyunun ağ protokol sürümü (sunucu uyumluluğu için). */
	//$ public static int protocolVersion() { return net.minecraft.SharedConstants.getCurrentVersion().getProtocolVersion(); }
	//#elif MC < 1.20.5
	//$ /** Oyunun ağ protokol sürümü (sunucu uyumluluğu için). */
	//$ public static int protocolVersion() { return net.minecraft.SharedConstants.getProtocolVersion(); }
	//#endif

	/** Metin rengi: 1.17'den beri Style.withColor sayı alır, öncesinde TextColor. */
	//#if MC >= 1.17
	public static int rgb(int c) { return c; }
	//#elif MC >= 1.16
	//$ public static net.minecraft.network.chat.TextColor rgb(int c) { return net.minecraft.network.chat.TextColor.fromRgb(c); }
	//#else
	//$ /** 1.16 öncesi metin yalnızca 16 sohbet rengini bilir: en yakını seçilir. */
	//$ public static net.minecraft.ChatFormatting rgb(int c) {
	//$ 	net.minecraft.ChatFormatting best = net.minecraft.ChatFormatting.WHITE;
	//$ 	long bestDistance = Long.MAX_VALUE;
	//$ 	for (net.minecraft.ChatFormatting f : net.minecraft.ChatFormatting.values()) {
	//$ 		Integer v = f.getColor();
	//$ 		if (v == null) continue;
	//$ 		long dr = ((v >> 16) & 0xFF) - ((c >> 16) & 0xFF), dg = ((v >> 8) & 0xFF) - ((c >> 8) & 0xFF), db = (v & 0xFF) - (c & 0xFF);
	//$ 		long d = dr * dr + dg * dg + db * db;
	//$ 		if (d < bestDistance) { bestDistance = d; best = f; }
	//$ 	}
	//$ 	return best;
	//$ }
	//#endif

	/** Oyun modunun uzun görünen adı ("Hayatta Kalma Modu"); 1.17 öncesinde kısa ad. */
	public static String gameModeName(net.minecraft.world.level.GameType mode) {
		//#if MC >= 1.17
		return mode.getLongDisplayName().getString();
		//#else
		//$ return mode.getDisplayName().getString();
		//#endif
	}

	public static int minY(Level level) {
		//#if MC >= 1.21.2
		return level.getMinY();
		//#elif MC >= 1.17
		//$ return level.getMinBuildHeight();
		//#else
		//$ return 0;
		//#endif
	}

	/** Paket korumasının boyut ölçümü için örnek player_position paketi. */
	public static ClientboundPlayerPositionPacket samplePosition(int teleportId) {
		//#if MC >= 1.21.2
		return new ClientboundPlayerPositionPacket(teleportId,
			new net.minecraft.world.entity.PositionMoveRotation(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO, 0f, 0f), java.util.Set.of());
		//#elif MC >= 1.19.4
		//$ return new ClientboundPlayerPositionPacket(0, 0, 0, 0f, 0f, java.util.Set.of(), teleportId);
		//#elif MC >= 1.17
		//$ return new ClientboundPlayerPositionPacket(0, 0, 0, 0f, 0f, java.util.Set.of(), teleportId, false);
		//#else
		//$ return new ClientboundPlayerPositionPacket(0, 0, 0, 0f, 0f, java.util.Set.of(), teleportId);
		//#endif
	}
}
