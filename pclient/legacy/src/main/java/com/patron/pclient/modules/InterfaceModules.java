package com.patron.pclient.modules;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.lf.Text189;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.ColorSetting;
import com.patron.pclient.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.Window;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/**
 * Minecraft'ın kendi arayüzünü ve görüntüsünü ayarlayan modüller (1.8.9 / 1.12.2). Kimlikler ve ayarlar diğer
 * sürümlerle aynıdır; profil her sürümde aynı görünür.
 */
public final class InterfaceModules {
	private InterfaceModules() {}

	private static Window window() { return new Window(MinecraftClient.getInstance()); }

	/** Skor tablosu: gizle, boyutlandır, dikey kaydır. */
	public static final class Scoreboard extends Module {
		public final BoolSetting hide = add(new BoolSetting("hide", "setting.hide", false));
		public final SliderSetting size = add(new SliderSetting("size", "setting.scale", 1, 0.5, 1.5, 0.05, "%.2fx"));
		public final SliderSetting offset = add(new SliderSetting("offset", "setting.verticalOffset", 0, -80, 80, 2, "%.0f"));

		public Scoreboard() { super("scoreboard", Category.VISUAL, "grid", false); }

		private static Scoreboard self() { return ModuleManager.get(Scoreboard.class); }

		public static boolean hidden() {
			Scoreboard m = self();
			return m.isEnabled() && m.hide.on();
		}

		/** Çizimi sağ-orta noktaya göre ölçekler; false dönerse dönüşüm uygulanmadı. */
		public static boolean begin() {
			Scoreboard m = self();
			if (!m.isEnabled()) return false;
			Window win = window();
			float s = m.size.get().floatValue(), w = (float) win.getScaledWidth(), h = (float) win.getScaledHeight() / 2f;
			GlStateManager.pushMatrix();
			GlStateManager.translate(w, h + m.offset.get().floatValue(), 0f);
			GlStateManager.scale(s, s, 1f);
			GlStateManager.translate(-w, -h, 0f);
			return true;
		}
	}

	/** Boss çubuğu: gizle ya da boyutlandır. */
	public static final class BossBar extends Module {
		public final BoolSetting hide = add(new BoolSetting("hide", "setting.hide", false));
		public final SliderSetting size = add(new SliderSetting("size", "setting.scale", 1, 0.5, 1.5, 0.05, "%.2fx"));

		public BossBar() { super("bossbar", Category.VISUAL, "flag", false); }

		private static BossBar self() { return ModuleManager.get(BossBar.class); }

		public static boolean hidden() {
			BossBar m = self();
			return m.isEnabled() && m.hide.on();
		}

		/** Ekranın üst ortasına göre ölçekler. */
		public static boolean begin() {
			BossBar m = self();
			if (!m.isEnabled()) return false;
			float s = m.size.get().floatValue(), cx = (float) window().getScaledWidth() / 2f;
			GlStateManager.pushMatrix();
			GlStateManager.translate(cx, 0f, 0f);
			GlStateManager.scale(s, s, 1f);
			GlStateManager.translate(-cx, 0f, 0f);
			return true;
		}
	}

	/** Ekranı kaplayan süs efektlerini kapatır. Görüşü kısıtlayan oyun etkilerine dokunmaz. */
	public static final class ScreenEffects extends Module {
		public final BoolSetting vignette = add(new BoolSetting("vignette", "setting.hideVignette", true));
		public final BoolSetting portal = add(new BoolSetting("portal", "setting.hidePortal", true));
		public final BoolSetting nausea = add(new BoolSetting("nausea", "setting.hideNausea", false));
		public final BoolSetting totem = add(new BoolSetting("totem", "setting.hideTotem", false));

		public ScreenEffects() { super("screeneffects", Category.VISUAL, "layers", false); }

		private static ScreenEffects self() { return ModuleManager.get(ScreenEffects.class); }

		public static boolean hideVignette() { return self().isEnabled() && self().vignette.on(); }

		public static boolean hidePortal() { return self().isEnabled() && self().portal.on(); }

		public static boolean hideNausea() { return self().isEnabled() && self().nausea.on(); }

		public static boolean hideTotem() { return self().isEnabled() && self().totem.on(); }
	}

	/** Sağ üstteki bildirimleri türüne göre gizler (1.8.9'da başarım bildirimi "ilerleme" sayılır). */
	public static final class HideToasts extends Module {
		public final BoolSetting advancements = add(new BoolSetting("advancements", "setting.toastAdvancements", true));
		public final BoolSetting recipes = add(new BoolSetting("recipes", "setting.toastRecipes", true));
		public final BoolSetting tutorial = add(new BoolSetting("tutorial", "setting.toastTutorial", true));
		public final BoolSetting system = add(new BoolSetting("system", "setting.toastSystem", false));

		public HideToasts() { super("toasts", Category.VISUAL, "close", false); }

		private static HideToasts self() { return ModuleManager.get(HideToasts.class); }

		/** Tür: "advancement" | "recipe" | "tutorial" | "system". */
		public static boolean blocks(String kind) {
			HideToasts m = self();
			if (!m.isEnabled()) return false;
			switch (kind) {
				case "advancement": return m.advancements.on();
				case "recipe": return m.recipes.on();
				case "tutorial": return m.tutorial.on();
				case "system": return m.system.on();
				default: return false;
			}
		}
	}

	/** Tab listesinde gecikme çubukları yerine milisaniye yazar. */
	public static final class TabPing extends Module {
		public TabPing() { super("tabping", Category.SERVER, "signal", false); }

		/** true: sayı çizildi, Minecraft'ın simgesi atlanmalı. */
		public static boolean draw(int width, int x, int y, PlayerListEntry info) {
			if (!ModuleManager.get(TabPing.class).isEnabled()) return false;
			int ms = info.getLatency();
			int color = ms <= 0 ? 0xFF9CA3AF : ms < 80 ? 0xFF4ADE80 : ms < 160 ? 0xFFFFD43B : 0xFFFF6B6B;
			String text = ms <= 0 ? "?" : Integer.toString(ms);
			net.minecraft.client.font.TextRenderer font = MinecraftClient.getInstance().textRenderer;
			GlStateManager.enableBlend();
			font.drawWithShadow(text, x + width - font.getStringWidth(text) - 1, y, color);
			GlStateManager.color(1f, 1f, 1f, 1f);
			return true;
		}
	}

	/** Üçüncü şahısta kendi isim etiketini gösterir. */
	public static final class OwnName extends Module {
		public OwnName() { super("ownname", Category.VISUAL, "user", false); }

		public static boolean shows(Object entity) {
			return ModuleManager.get(OwnName.class).isEnabled() && entity == MinecraftClient.getInstance().player;
		}
	}

	/** Sohbet: uzun geçmiş, tekrarları birleştirme, adın geçince vurgu ve ses. */
	public static final class ChatPlus extends Module {
		private static final int VANILLA_HISTORY = 100;
		public final SliderSetting history = add(new SliderSetting("history", "setting.chatHistory", 500, 100, 2000, 100, "%.0f"));
		public final BoolSetting compact = add(new BoolSetting("compact", "setting.chatCompact", true));
		public final BoolSetting mentions = add(new BoolSetting("mentions", "setting.chatMentions", true));
		public final BoolSetting sound = add(new BoolSetting("sound", "setting.chatMentionSound", true));
		public final ColorSetting color = add(new ColorSetting("color", "setting.color", 0xFFFFD43B));

		private String last;
		private int repeats;

		public ChatPlus() { super("chatplus", Category.SERVER, "chat", false); }

		private static ChatPlus self() { return ModuleManager.get(ChatPlus.class); }

		public static int historyLimit() {
			ChatPlus m = self();
			return m.isEnabled() ? m.history.get().intValue() : VANILLA_HISTORY;
		}

		/** Art arda gelen aynı mesajın kaçıncı tekrarı olduğunu döner (1: yeni mesaj). */
		public static int repeatOf(Text message) {
			ChatPlus m = self();
			if (!m.isEnabled() || !m.compact.on() || message == null) return 1;
			String text = message.asUnformattedString();
			if (text.equals(m.last)) return ++m.repeats;
			m.last = text;
			m.repeats = 1;
			return 1;
		}

		public static Text decorate(Text message, int repeat) {
			ChatPlus m = self();
			if (!m.isEnabled() || message == null) return message;
			Text out = null;
			if (repeat == 1 && m.mentions.on() && m.mentionsMe(message.asUnformattedString())) {
				out = new LiteralText("● ").setStyle(new Style().setFormatting(Text189.nearest(m.color.get() & 0xFFFFFF))).append(message.copy());
				if (m.sound.on()) Text189.mentionSound();
			}
			if (repeat > 1) out = message.copy().append(new LiteralText(" (x" + repeat + ")").setStyle(new Style().setFormatting(Text189.nearest(0xAEB3BF))));
			return out != null ? out : message;
		}

		/** Kendi mesajı (adı gönderen kısmında) anılma sayılmaz; kural çekirdekte (ChatNames). */
		private boolean mentionsMe(String text) {
			return com.patron.pclient.util.ChatNames.mentions(text, MinecraftClient.getInstance().getSession().getUsername());
		}
	}

	/** Baktığın bloğun çerçevesi: renk ve kalınlık. */
	public static final class BlockOutline extends Module {
		public final ColorSetting color = add(new ColorSetting("color", "setting.color", 0xFFFF2A3D));
		public final SliderSetting thickness = add(new SliderSetting("thickness", "setting.thickness", 3, 1, 8, 0.5, "%.1f"));

		public BlockOutline() { super("blockoutline", Category.VISUAL, "box", false); }

		private static BlockOutline self() { return ModuleManager.get(BlockOutline.class); }

		public static boolean active() { return self().isEnabled(); }

		public static int color() { return self().color.get(); }

		public static float width() { return self().thickness.get().floatValue(); }
	}

	/** Hasar alan varlıkların rengi (1.8.9/1.12.2'de doku değil, çizim sırasında verilen GL rengidir). */
	public static final class HitColor extends Module {
		public final ColorSetting color = add(new ColorSetting("color", "setting.color", 0xFF38BDF8));

		public HitColor() { super("hitcolor", Category.VISUAL, "sword", false); }

		/** Kırmızı yerine kullanılacak renk {r, g, b} (0..1); modül kapalıyken null. */
		public static float[] rgb() {
			HitColor m = ModuleManager.get(HitColor.class);
			if (!m.isEnabled()) return null;
			int c = m.color.get();
			return new float[] { (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f };
		}
	}

	/** Birinci şahısta el ve eşya: boyut ve konum. */
	public static final class HandView extends Module {
		public final SliderSetting size = add(new SliderSetting("size", "setting.scale", 1, 0.4, 1.4, 0.05, "%.2fx"));
		public final SliderSetting x = add(new SliderSetting("x", "setting.handX", 0, -0.6, 0.6, 0.02, "%.2f"));
		public final SliderSetting y = add(new SliderSetting("y", "setting.handY", 0, -0.6, 0.6, 0.02, "%.2f"));
		public final SliderSetting z = add(new SliderSetting("z", "setting.handZ", 0, -0.6, 0.6, 0.02, "%.2f"));

		public HandView() { super("handview", Category.VISUAL, "shirt", false); }

		public static boolean begin() {
			HandView m = ModuleManager.get(HandView.class);
			if (!m.isEnabled()) return false;
			float s = m.size.get().floatValue();
			GlStateManager.pushMatrix();
			GlStateManager.translate(m.x.get().floatValue(), m.y.get().floatValue(), m.z.get().floatValue());
			GlStateManager.scale(s, s, s);
			return true;
		}
	}
}
