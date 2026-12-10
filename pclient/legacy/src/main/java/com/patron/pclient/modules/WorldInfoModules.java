package com.patron.pclient.modules;

import com.patron.pclient.L;
import com.patron.pclient.gui.PixelIcons;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.SliderSetting;
import com.patron.pclient.platform.Gfx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.resource.ResourcePackLoader;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Envanter, hedef ve kaynak paketi bilgisi gösteren modüller (1.8.9 / 1.12.2). */
public final class WorldInfoModules {
	private WorldInfoModules() {}

	private static TextRenderer font() { return MinecraftClient.getInstance().textRenderer; }

	/** Ok, inci, altın elma ve totem sayıları (1.8.9'da totem yoktur: sayısı hep 0). */
	public static final class ItemCounter extends HudModule {
		public final BoolSetting arrows = add(new BoolSetting("arrows", "setting.countArrows", true));
		public final BoolSetting pearls = add(new BoolSetting("pearls", "setting.countPearls", true));
		public final BoolSetting apples = add(new BoolSetting("apples", "setting.countApples", true));
		public final BoolSetting totems = add(new BoolSetting("totems", "setting.countTotems", true));
		public final BoolSetting hideEmpty = add(new BoolSetting("hideEmpty", "setting.hideEmpty", true));

		private static final class Row {
			final Item icon;
			final int count;

			Row(Item icon, int count) {
				this.icon = icon;
				this.count = count;
			}
		}

		private List<Row> cached = Collections.emptyList();

		public ItemCounter() { super("items", Category.HUD, "bag", false, 0.996, 0.45); }

		private static Item totem() {
			//#if MC >= 1.12
			//$ return Items.TOTEM_OF_UNDYING;
			//#else
			return null;
			//#endif
		}

		private static int count(Item... items) {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.player == null) return 0;
			PlayerInventory inv = mc.player.inventory;
			int n = 0;
			for (int i = 0; i < inv.getInvSize(); i++) {
				ItemStack s = inv.getInvStack(i);
				if (s == null) continue;
				for (Item it : items) if (it != null && s.getItem() == it) n += com.patron.pclient.lf.Stacks189.count(s);
			}
			return n;
		}

		private List<Row> rows(boolean preview) {
			List<Row> out = new ArrayList<>();
			//#if MC >= 1.12
			//$ Item[] arrowItems = { Items.ARROW, Items.SPECTRAL_ARROW, Items.TIPPED_ARROW };
			//#else
			Item[] arrowItems = { Items.ARROW };
			//#endif
			if (arrows.on()) out.add(new Row(Items.ARROW, preview ? 64 : count(arrowItems)));
			if (pearls.on()) out.add(new Row(Items.ENDER_PEARL, preview ? 16 : count(Items.ENDER_PEARL)));
			// Büyülü altın elma 1.8.9/1.12.2'de altın elmanın bir türüdür; aynı eşya olarak sayılır.
			if (apples.on()) out.add(new Row(Items.GOLDEN_APPLE, preview ? 12 : count(Items.GOLDEN_APPLE)));
			if (totems.on()) out.add(new Row(totem(), preview ? 2 : count(totem())));
			if (!preview && hideEmpty.on()) {
				List<Row> kept = new ArrayList<>();
				for (Row r : out) if (r.count != 0) kept.add(r);
				out = kept;
			}
			return out;
		}

		@Override public void tick() { cached = rows(false); }

		@Override public boolean visible(boolean preview) { return preview || !cached.isEmpty(); }

		@Override protected void draw(Gfx g, boolean preview) {
			List<Row> list = preview ? rows(true) : cached;
			boolean items = MinecraftClient.getInstance().world != null;
			int tw = 0;
			for (Row r : list) tw = Math.max(tw, font().getStringWidth(String.valueOf(r.count)));
			w = 22 + tw + 6;
			h = list.size() * 18 + 2;
			if (background.on()) Theme.hudBox(g, 0, 0, w, h);
			for (int i = 0; i < list.size(); i++) {
				Row r = list.get(i);
				int y = 1 + i * 18;
				// Dünya yüklenmeden (ya da eşya bu sürümde yokken) piksel simge çizilir.
				if (items && r.icon != null) g.item(new ItemStack(r.icon), 3, y);
				else PixelIcons.draw(g, "bag", 6, y + 4, 1, 0xFF7DD3FC);
				g.text(String.valueOf(r.count), 22, y + 5, r.count == 0 ? 0xFFFF6B6B : color.get(), true);
			}
		}
	}

	/** Baktığın blok veya varlık: ad, simge, konum ve can. */
	public static final class TargetInfo extends HudModule {
		public final BoolSetting blocks = add(new BoolSetting("blocks", "setting.showBlocks", true));
		public final BoolSetting entities = add(new BoolSetting("entities", "setting.showEntities", true));
		public final BoolSetting coords = add(new BoolSetting("coords", "setting.showCoords", true));

		public TargetInfo() { super("target", Category.HUD, "eye", false, 0.5, 0.12); }

		private static final class Info {
			final String name, detail;
			final ItemStack icon;
			final float health;

			Info(String name, String detail, ItemStack icon, float health) {
				this.name = name;
				this.detail = detail;
				this.icon = icon;
				this.health = health;
			}
		}

		private Info cached;

		private Info info(boolean preview) {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (preview) return new Info(L.t("hud.targetSample"), "128, 12, -340", null, -1);
			BlockHitResult hit = mc.result;
			if (mc.world == null || hit == null) return null;
			if (blocks.on() && hit.type == BlockHitResult.Type.BLOCK && hit.getBlockPos() != null) {
				BlockPos pos = hit.getBlockPos();
				BlockState s = mc.world.getBlockState(pos);
				Block block = s.getBlock();
				//#if MC >= 1.12
				//$ if (s.getMaterial() == net.minecraft.block.material.Material.AIR) return null;
				//$ ItemStack stack = block.getItemStack(mc.world, pos, s);
				//$ if (stack.isEmpty()) stack = null;
				//#else
				if (block.getMaterial() == net.minecraft.block.material.Material.AIR) return null;
				Item item = Item.fromBlock(block);
				ItemStack stack = item == null ? null : new ItemStack(item, 1, block.getMeta(mc.world, pos));
				//#endif
				String name = stack != null ? stack.getCustomName() : block.getTranslatedName();
				return new Info(name, coords.on() ? pos.getX() + ", " + pos.getY() + ", " + pos.getZ() : null, stack, -1);
			}
			if (entities.on() && hit.type == BlockHitResult.Type.ENTITY && hit.entity != null) {
				Entity ent = hit.entity;
				float hp = ent instanceof LivingEntity ? ((LivingEntity) ent).getHealth() : -1;
				String detail = ent instanceof LivingEntity
					? String.format(Locale.ROOT, "%.1f / %.0f", ((LivingEntity) ent).getHealth(), ((LivingEntity) ent).getMaxHealth()) : null;
				return new Info(ent.getName().asUnformattedString(), detail, null, hp);
			}
			return null;
		}

		@Override public void tick() { cached = info(false); }

		@Override public boolean visible(boolean preview) { return preview || cached != null; }

		@Override protected void draw(Gfx g, boolean preview) {
			Info i = preview ? info(true) : cached;
			if (i == null) return;
			TextRenderer font = font();
			int tx = i.icon != null ? 24 : 6;
			w = tx + Math.max(font.getStringWidth(i.name), i.detail == null ? 0 : font.getStringWidth(i.detail) + (i.health >= 0 ? 10 : 0)) + 6;
			h = i.detail == null ? 18 : 26;
			if (background.on()) Theme.hudBox(g, 0, 0, w, h);
			if (i.icon != null) g.item(i.icon, 4, (h - 16) / 2);
			g.text(i.name, tx, 4, color.get(), true);
			if (i.detail != null) {
				int dx = tx;
				if (i.health >= 0) {
					g.text("❤", dx, 14, 0xFFFF4D5E, true);
					dx += 10;
				}
				g.text(i.detail, dx, 14, 0xFFAEB3BF, true);
			}
		}
	}

	/** Etkin kaynak paketlerinin adları. */
	public static final class Packs extends HudModule {
		private static final int REFRESH_TICKS = 20;
		public final SliderSetting max = add(new SliderSetting("max", "setting.maxRows", 4, 1, 8, 1, "%.0f"));
		private List<String> cached = Collections.emptyList();
		private int timer = REFRESH_TICKS;

		public Packs() { super("packs", Category.HUD, "layers", false, 0.004, 0.40); }

		private List<String> names(boolean preview) {
			if (preview) return Arrays.asList("PClient PvP 16x", "Faithful 32x");
			List<String> out = new ArrayList<>();
			for (ResourcePackLoader.Entry p : MinecraftClient.getInstance().getResourcePackLoader().getSelectedResourcePacks()) {
				String name = p.getName();
				if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) name = name.substring(0, name.length() - 4);
				out.add(name);
			}
			return out.subList(0, Math.min(out.size(), (int) Math.round(max.get())));
		}

		@Override public void tick() {
			if (++timer < REFRESH_TICKS) return;
			timer = 0;
			cached = names(false);
		}

		@Override public boolean visible(boolean preview) { return preview || !cached.isEmpty(); }

		@Override protected void draw(Gfx g, boolean preview) { linesBox(g, preview ? names(true) : cached); }
	}
}
