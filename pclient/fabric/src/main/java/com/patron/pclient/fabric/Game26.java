package com.patron.pclient.fabric;

import com.mojang.blaze3d.Blaze3D;
import com.patron.pclient.PClient;
import com.patron.pclient.platform.Game;
import java.net.URI;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Path;
import java.util.Locale;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/** Minecraft 26.3 oyun bilgileri. */
public final class Game26 implements Game {
	private static Minecraft mc() { return Minecraft.getInstance(); }

	@Override public String minecraftVersion() { return SharedConstants.getCurrentVersion().name(); }
	@Override public Path gameDir() { return mc().gameDirectory.toPath(); }
	@Override public String languageCode() { return mc().options.languageCode; }
	@Override public String clipboard() { return mc().keyboardHandler.getClipboard(); }
	@Override public void setClipboard(String s) { mc().keyboardHandler.setClipboard(s); }
	@Override public boolean inWorld() { return mc().level != null; }
	@Override public boolean isLocalServer() { return mc().isLocalServer(); }
	@Override public int fps() { return mc().getFps(); }
	@Override public boolean isKeyDown(int key) { return key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(key); }
	@Override public String keyName(int key) { return InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString(); }
	@Override public void execute(Runnable task) { mc().execute(task); }
	@Override public void openUri(String uri) { Blaze3D.openUri(URI.create(uri)); }
	@Override public void openPath(Path path) { Blaze3D.openPath(path); }
	@Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
	@Override public String modVersion() { return PClient.version; }
	@Override public boolean resourcePackActive(String id) { return mc().getResourcePackRepository().getSelectedIds().contains(id); }

	@Override public boolean toggleResourcePack(String id) {
		var repository = mc().getResourcePackRepository();
		repository.reload();
		if (repository.getSelectedIds().contains(id)) repository.removePack(id);
		else if (!repository.addPack(id)) return false;
		mc().options.updateResourcePacks(repository);
		return true;
	}

	@Override public String playerName() { return mc().getUser().getName(); }
	@Override public java.util.UUID playerUuid() { return mc().getUser().getProfileId(); }
	/** 26.3 (SDL): karakter olayları için metin girişi açıkça başlatılmalıdır. */
	@Override public void textInput(boolean on) { if (mc().gui.screen() != null) mc().onTextInputFocusChange(mc().gui.screen(), on); }
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		SessionSwap.run(name, uuid, token, xuid, local, done);
	}

	@Override public String worldKey() {
		Minecraft mc = mc();
		if (mc.level == null) return null;
		if (mc.getSingleplayerServer() != null) {
			Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			return "sp:" + (root.getFileName() == null ? "world" : root.getFileName().toString());
		}
		if (mc.getCurrentServer() != null) return "mp:" + mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		return null;
	}

	@Override public String dimension() {
		var level = mc().level;
		return level == null ? "" : level.dimension().identifier().toString();
	}

	@Override public double[] playerPos() {
		var p = mc().player;
		return p == null ? null : new double[] { p.getX(), p.getY(), p.getZ() };
	}

	@Override public int[] playerBlockPos() {
		var p = mc().player;
		if (p == null) return null;
		var pos = p.blockPosition();
		return new int[] { pos.getX(), pos.getY(), pos.getZ() };
	}

	@Override public boolean isValidAddress(String address) {
		return net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(address);
	}

	@Override public String currentServer() {
		var cur = mc().getCurrentServer();
		return cur == null ? null : cur.ip;
	}

	/** Çıkıştan önce açık olan ekran: bağlantı ekranında "İptal" oraya döner (eskiden arkadaşlar ekranıydı). */
	private net.minecraft.client.gui.screens.Screen connectParent;

	@Override public void disconnect() {
		connectParent = mc().gui.screen();
		if (mc().level != null) mc().disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
	}

	@Override public void connect(String address) {
		var parent = connectParent != null ? connectParent : mc().gui.screen();
		connectParent = null;
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(parent, mc(),
			net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address),
			new net.minecraft.client.multiplayer.ServerData(address, address, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
	}

	@Override public void playMessageSound() {
		mc().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.7F, 0.9F));
	}

	@Override public void grabMouse() { mc().mouseHandler.grabMouse(); }
}
