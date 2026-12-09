package com.patron.pclient.lf;

import com.patron.pclient.platform.EffectInfo;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.VehicleInfo;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Minecraft 1.8.9 oyuncusunun HUD'a verilen görünümü (her okumada günceldir). */
final class Player189 implements PlayerView {
	private static final ItemInfo EMPTY = new ItemInfo(null, true, false, 0, 0, 0, "");
	private final ClientPlayerEntity p;

	Player189(ClientPlayerEntity p) { this.p = p; }

	/** 1.8.9'da boş yuva null'dur. */
	static ItemInfo item(ItemStack s) {
		//#if MC >= 1.12
		//$ if (s == null || s.isEmpty()) return EMPTY;
		//$ return new ItemInfo(s, false, s.isDamageable(), s.getMaxDamage(), s.getDamage(), s.getCount(), s.hasCustomName() ? s.getCustomName() : null);
		//#else
		if (s == null || s.getItem() == null) return EMPTY;
		return new ItemInfo(s, false, s.isDamageable(), s.getMaxDamage(), s.getDamage(), s.count, s.getCustomName());
		//#endif
	}

	static EffectInfo effect(StatusEffectInstance e) {
		//#if MC >= 1.12
		//$ StatusEffect type = e.getStatusEffect();
		//#else
		StatusEffect type = StatusEffect.STATUS_EFFECTS[e.getEffectId()];
		//#endif
		String name = type == null ? e.getTranslationKey() : I18n.translate(type.getTranslationKey());
		return new EffectInfo(type == null ? "minecraft:unknown" : Effects189.name(type), name, e.getAmplifier(), e.getDuration(), false);
	}

	private BlockPos pos() { return new BlockPos(p); }

	@Override public double x() { return p.x; }
	@Override public double y() { return p.y; }
	@Override public double z() { return p.z; }
	@Override public int blockX() { return MathHelper.floor(p.x); }
	@Override public int blockY() { return MathHelper.floor(p.y); }
	@Override public int blockZ() { return MathHelper.floor(p.z); }
	@Override public float yaw() { return p.yaw; }
	@Override public float pitch() { return p.pitch; }
	@Override public String facing() { return p.getHorizontalDirection().getName(); }

	/** 1.8.9 biyomlarının yalnızca görünen adı var ("Extreme Hills"); çekirdek kimlik bekler. */
	@Override public String biome() {
		World level = MinecraftClient.getInstance().world;
		if (level == null) return "minecraft:plains";
		//#if MC >= 1.12
		//$ net.minecraft.world.biome.Biome b = level.getBiome(pos());
		//$ String name = b.getName();
		//$ net.minecraft.util.Identifier key = net.minecraft.world.biome.Biome.REGISTRY.getIdentifier(b);
		//$ String id = key != null ? key.toString() : "minecraft:" + name.toLowerCase(Locale.ROOT).replace(' ', '_');
		//#else
		String name = level.getBiome(pos()).name;
		String id = "minecraft:" + name.toLowerCase(Locale.ROOT).replace(' ', '_');
		//#endif
		BIOME_NAMES.put("biome." + id.replace(':', '.'), name);
		return id;
	}

	/** Çekirdek biyom adını "biome.minecraft.<id>" çevirisinden ister; 1.8.9'da bu anahtar yok, oyunun adı kullanılır. */
	static final java.util.Map<String, String> BIOME_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

	@Override public boolean sneaking() { return p.isSneaking(); }
	@Override public int hurtTime() { return p.hurtTime; }
	@Override public float health() { return p.getHealth(); }
	@Override public float maxHealth() { return p.getMaxHealth(); }
	@Override public boolean dead() { return !p.isAlive() || p.getHealth() <= 0; }
	@Override public int food() { return p.getHungerManager().getFoodLevel(); }
	@Override public float saturation() { return p.getHungerManager().getSaturationLevel(); }

	@Override public int blockLight() {
		World level = MinecraftClient.getInstance().world;
		return level == null ? 0 : level.getLightAtPos(LightType.BLOCK, pos());
	}

	@Override public int skyLight() {
		World level = MinecraftClient.getInstance().world;
		return level == null ? 0 : level.getLightAtPos(LightType.SKY, pos());
	}

	@Override public ItemInfo mainHand() { return item(p.getMainHandStack()); }

	/** Zırh yuvaları: 0 ayak, 1 bacak, 2 göğüs, 3 kafa. */
	@Override public ItemInfo slot(String slot) {
		int i = slot.equals("head") ? 3 : slot.equals("chest") ? 2 : slot.equals("legs") ? 1 : 0;
		//#if MC >= 1.12
		//$ return item(p.inventory.getArmor(i));
		//#else
		return item(p.getArmorSlot(i));
		//#endif
	}

	/** Modern sıra: ana el, ikinci el (1.8.9'da yok), ayak, bacak, göğüs, kafa. */
	@Override public List<ItemInfo> equipment() {
		List<ItemInfo> out = new ArrayList<>();
		out.add(mainHand());
		//#if MC >= 1.12
		//$ out.add(item(p.getOffHandStack()));
		//$ for (int i = 0; i < 4; i++) out.add(item(p.inventory.getArmor(i)));
		//#else
		out.add(EMPTY);
		for (int i = 0; i < 4; i++) out.add(item(p.getArmorSlot(i)));
		//#endif
		return out;
	}

	@Override public List<EffectInfo> effects() {
		List<EffectInfo> out = new ArrayList<>();
		for (StatusEffectInstance e : p.getStatusEffectInstances()) out.add(effect(e));
		return out;
	}

	@Override public VehicleInfo vehicle() {
		//#if MC >= 1.12
		//$ Entity v = p.getVehicle();
		//#else
		Entity v = p.vehicle;
		//#endif
		if (v == null) return null;
		boolean living = v instanceof LivingEntity;
		LivingEntity l = living ? (LivingEntity) v : null;
		return new VehicleInfo(v, v.getName().asUnformattedString(), v.x, v.z, living, living ? l.getHealth() : 0, living ? l.getMaxHealth() : 0);
	}
}
