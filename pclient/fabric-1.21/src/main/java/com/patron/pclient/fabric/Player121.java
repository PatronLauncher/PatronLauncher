package com.patron.pclient.fabric;

import com.patron.pclient.platform.EffectInfo;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.VehicleInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;

/** Minecraft 1.21.11 oyuncusunun HUD'a verilen görünümü (her okumada günceldir). */
final class Player121 implements PlayerView {
	private final LocalPlayer p;

	Player121(LocalPlayer p) { this.p = p; }

	static ItemInfo item(ItemStack s) {
		return new ItemInfo(s, s.isEmpty(), s.isDamageableItem(), s.getMaxDamage(), s.getDamageValue(), s.getCount(), s.getHoverName().getString());
	}

	static EffectInfo effect(MobEffectInstance e) {
		//#if MC >= 1.20.5
		return new EffectInfo(e.getEffect().getRegisteredName(), e.getEffect().value().getDisplayName().getString(), e.getAmplifier(),
			e.getDuration(), e.isInfiniteDuration());
		//#else
		//$ return new EffectInfo(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect())),
		//$ 	e.getEffect().getDisplayName().getString(), e.getAmplifier(), e.getDuration(), infinite(e));
		//#endif
	}

	//#if MC < 1.19.4
	//$ /** Süresiz etki bayrağı 1.19.4'te geldi. */
	//$ private static boolean infinite(MobEffectInstance e) { return false; }
	//#elif MC < 1.20.5
	//$ private static boolean infinite(MobEffectInstance e) { return e.isInfiniteDuration(); }
	//#endif

	@Override public double x() { return p.getX(); }
	@Override public double y() { return p.getY(); }
	@Override public double z() { return p.getZ(); }
	@Override public int blockX() { return p.getBlockX(); }
	@Override public int blockY() { return p.getBlockY(); }
	@Override public int blockZ() { return p.getBlockZ(); }
	@Override public float yaw() { return p.getYRot(); }
	@Override public float pitch() { return p.getXRot(); }
	@Override public String facing() { return p.getDirection().getName(); }

	@Override public String biome() {
		var level = Minecraft.getInstance().level;
		if (level == null) return "minecraft:plains";
		//#if MC >= 1.20.5
		return level.getBiome(p.blockPosition()).getRegisteredName();
		//#elif MC >= 1.18.2
		//$ return level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
		//#elif MC >= 1.16
		//$ var key = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.BIOME_REGISTRY).getKey(level.getBiome(p.blockPosition()));
		//$ return key == null ? "minecraft:plains" : key.toString();
		//#else
		//$ var key = net.minecraft.core.Registry.BIOME.getKey(level.getBiome(p.blockPosition()));
		//$ return key == null ? "minecraft:plains" : key.toString();
		//#endif
	}

	@Override public boolean sneaking() { return p.isShiftKeyDown(); }
	@Override public int hurtTime() { return p.hurtTime; }
	@Override public float health() { return p.getHealth(); }
	@Override public float maxHealth() { return p.getMaxHealth(); }
	@Override public boolean dead() { return p.isDeadOrDying(); }
	@Override public int food() { return p.getFoodData().getFoodLevel(); }
	@Override public float saturation() { return p.getFoodData().getSaturationLevel(); }

	@Override public int blockLight() {
		var level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getBrightness(LightLayer.BLOCK, p.blockPosition());
	}

	@Override public int skyLight() {
		var level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getBrightness(LightLayer.SKY, p.blockPosition());
	}

	@Override public ItemInfo mainHand() { return item(p.getMainHandItem()); }

	@Override public ItemInfo slot(String slot) {
		EquipmentSlot s = slot.equals("head") ? EquipmentSlot.HEAD : slot.equals("chest") ? EquipmentSlot.CHEST
			: slot.equals("legs") ? EquipmentSlot.LEGS : EquipmentSlot.FEET;
		return item(p.getItemBySlot(s));
	}

	@Override public List<ItemInfo> equipment() {
		List<ItemInfo> out = new ArrayList<>();
		for (EquipmentSlot s : EquipmentSlot.values()) out.add(item(p.getItemBySlot(s)));
		return out;
	}

	@Override public List<EffectInfo> effects() {
		List<EffectInfo> out = new ArrayList<>();
		for (MobEffectInstance e : p.getActiveEffects()) out.add(effect(e));
		return out;
	}

	@Override public VehicleInfo vehicle() {
		Entity v = p.getVehicle();
		if (v == null) return null;
		boolean living = v instanceof LivingEntity;
		LivingEntity l = living ? (LivingEntity) v : null;
		return new VehicleInfo(v, v.getDisplayName().getString(), v.getX(), v.getZ(), living, living ? l.getHealth() : 0, living ? l.getMaxHealth() : 0);
	}
}
