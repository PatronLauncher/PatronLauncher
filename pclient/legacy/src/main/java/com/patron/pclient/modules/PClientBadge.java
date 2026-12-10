package com.patron.pclient.modules;

import com.patron.pclient.bridge.Presence;
import com.patron.pclient.lf.Text189;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * PClient oyuncularının TAB'da, sohbette ve kafalarının üstündeki isim etiketinde adının önünde piksel logo
 * gösterir. Başka oyuncuların PClient kullandığı varlık servisinden (Presence) öğrenilir; logo yalnızca
 * PClient'ta görünür. 1.8.9/1.12.2'de logo özel bir karakterdir; yazı tipi karışımı onu çizer.
 */
public final class PClientBadge extends Module {
	private static final int SYNC_TICKS = 20 * 30;
	private static final String GLYPH = Text189.BADGE + " ";

	private int ticks;

	public PClientBadge() { super("pclientbadge", Category.SERVER, "user", true); }

	private static boolean active() { return ModuleManager.get(PClientBadge.class).isEnabled(); }

	private static ClientPlayNetworkHandler net() { return MinecraftClient.getInstance().getNetworkHandler(); }

	@Override public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientPlayNetworkHandler net = net();
		if (net == null || mc.player == null || mc.isInSingleplayer()) {
			ticks = 0;
			return;
		}
		if (ticks++ % SYNC_TICKS != 0) return;
		List<UUID> players = new ArrayList<>();
		for (PlayerListEntry info : net.getPlayerList()) players.add(info.getProfile().getId());
		Presence.sync(mc.player.getUuid(), players);
	}

	@Override protected void onDisable() { Presence.clear(); }

	private static boolean isUser(UUID id) {
		PlayerEntity player = MinecraftClient.getInstance().player;
		return id != null && (player != null && id.equals(player.getUuid()) || Presence.isOnline(id));
	}

	/** TAB listesindeki ad (biçim kodlu metin). */
	public static String tab(PlayerListEntry info, String name) {
		if (name == null || !active() || !isUser(info.getProfile().getId())) return name;
		return GLYPH + name;
	}

	/** Oyuncunun kafasının üstündeki isim etiketi; yalnızca adın kendisi (skor satırı değil) rozet alır. */
	public static String nameTag(Entity entity, String label) {
		if (label == null || !(entity instanceof PlayerEntity) || !active() || !isUser(entity.getUuid())) return label;
		return label.equals(entity.getName().asFormattedString()) ? GLYPH + label : label;
	}

	public static Text chat(Text message) {
		ClientPlayNetworkHandler net = net();
		if (message == null || net == null || !active()) return message;
		String head = com.patron.pclient.util.ChatNames.head(message.asUnformattedString());
		if (head.isEmpty()) return message;
		int at = -1;
		for (PlayerListEntry info : net.getPlayerList()) {
			if (!isUser(info.getProfile().getId())) continue;
			int found = com.patron.pclient.util.ChatNames.nameIndex(head, info.getProfile().getName());
			if (found >= 0 && (at < 0 || found < at)) at = found;
		}
		return at < 0 ? message : insertAt(message, at);
	}

	/** Renkleri ve tıklama olaylarını koruyarak logoyu verilen karakterin önüne ekler. */
	public static Text insertAt(Text message, int at) {
		Text out = new LiteralText("");
		int offset = 0;
		boolean placed = false;
		for (Text part : message) {
			String text = part.computeValue();
			int start = offset;
			offset += text.length();
			if (placed || at >= offset) {
				out.append(new LiteralText(text).setStyle(part.getStyle().deepCopy()));
				continue;
			}
			placed = true;
			if (at > start) out.append(new LiteralText(text.substring(0, at - start)).setStyle(part.getStyle().deepCopy()));
			out.append(new LiteralText(GLYPH));
			out.append(new LiteralText(text.substring(at - start)).setStyle(part.getStyle().deepCopy()));
		}
		return out;
	}
}
