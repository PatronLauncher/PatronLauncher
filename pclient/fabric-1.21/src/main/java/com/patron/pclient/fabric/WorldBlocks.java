package com.patron.pclient.fabric;

import com.patron.pclient.builds.BlockDef;
import com.patron.pclient.platform.WorldPort;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
//#if MC >= 1.20.5
import net.minecraft.world.level.chunk.status.ChunkStatus;
//#else
//$ import net.minecraft.world.level.chunk.ChunkStatus;
//#endif

/** Yapı atölyesinin dünyadaki blokları okuması ve oyuncunun kendi dünyasına koyması. Hayaletin çizimi alt sınıftadır. */
public abstract class WorldBlocks implements WorldPort {
	//#if MC < 1.21.5
	//$ /** Atölye blok koyarken doğru (yalnızca sunucu iş parçacığında): blokların koyulma/kaldırılma tepkileri çalışmaz. */
	//$ public static boolean quiet;
	//#endif

	private static Minecraft mc() { return Minecraft.getInstance(); }

	@Override public boolean has(String name) {
		Identifier id = Identifier.tryParse(name);
		return id != null && BuiltInRegistries.BLOCK.containsKey(id);
	}

	@Override public Object state(BlockDef def) {
		BlockState state = Mc.block(Mc.id(def.id())).defaultBlockState();
		for (Map.Entry<String, String> e : def.props.entrySet()) {
			Property<?> p = state.getBlock().getStateDefinition().getProperty(e.getKey());
			if (p != null) state = with(state, p, e.getValue());
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> p, String value) {
		return p.getValue(value).map(v -> state.setValue(p, v)).orElse(state);
	}

	@Override public BlockDef describe(Object state) {
		BlockState s = (BlockState) state;
		Map<String, String> props = new TreeMap<>();
		for (Property<?> p : s.getProperties()) props.put(p.getName(), value(s, p));
		return new BlockDef(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(), props);
	}

	private static <T extends Comparable<T>> String value(BlockState s, Property<T> p) { return p.getName(s.getValue(p)); }

	@Override public Object block(int x, int y, int z) {
		var level = mc().level;
		return level == null || level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) == null ? null : level.getBlockState(new BlockPos(x, y, z));
	}

	@Override public boolean open(Object state) { return replaceable((BlockState) state); }

	private static boolean replaceable(BlockState s) {
		//#if MC >= 1.19.4
		return s.canBeReplaced();
		//#else
		//$ return s.getMaterial().isReplaceable();
		//#endif
	}

	@Override public int bottom() {
		//#if MC >= 1.21.2
		return mc().level == null ? 0 : mc().level.getMinY();
		//#elif MC >= 1.17
		//$ return mc().level == null ? 0 : mc().level.getMinBuildHeight();
		//#else
		//$ return 0;
		//#endif
	}

	@Override public int top() {
		//#if MC >= 1.17
		return mc().level == null ? 256 : bottom() + mc().level.getHeight();
		//#else
		//$ return 256;
		//#endif
	}

	private static boolean same(ItemStack a, Object stack) { return a.getItem() == ((ItemStack) stack).getItem(); }

	private static int selected(Inventory all) {
		//#if MC >= 1.21.5
		return all.getSelectedSlot();
		//#else
		//$ return all.selected;
		//#endif
	}

	private static void selected(Inventory all, int slot) {
		//#if MC >= 1.21.5
		all.setSelectedSlot(slot);
		//#else
		//$ all.selected = slot;
		//#endif
	}

	@Override public int carried(Object stack) {
		if (mc().player == null) return 0;
		Inventory all = mc().player.getInventory();
		int n = 0;
		for (int i = 0; i < all.getContainerSize(); i++) if (same(all.getItem(i), stack)) n += all.getItem(i).getCount();
		return n;
	}

	@Override public boolean creative() { return mc().player != null && abilities().instabuild; }

	private static net.minecraft.world.entity.player.Abilities abilities() {
		//#if MC >= 1.17
		return mc().player.getAbilities();
		//#else
		//$ return mc().player.abilities;
		//#endif
	}

	@Override public boolean select(Object stack) {
		if (mc().player == null) return false;
		Inventory all = mc().player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (!same(all.getItem(i), stack)) continue;
			selected(all, i);
			return true;
		}
		return false;
	}

	@Override public void swing() {
		if (mc().player != null) mc().player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
	}

	/** Kısayol çubuğundaysa seçilir; envanterdeyse seçili yuvayla yer değiştirir (oyunun envanter tıklaması); yaratıcıda verilir. */
	@Override public boolean pick(Object stack) {
		var p = mc().player;
		if (p == null || mc().gameMode == null) return false;
		if (select(stack)) return true;
		Inventory all = p.getInventory();
		for (int i = 9; i < 36; i++) {
			if (!same(all.getItem(i), stack)) continue;
			mc().gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, selected(all), net.minecraft.world.inventory.ClickType.SWAP, p);
			return true;
		}
		if (!creative()) return false;
		// Yaratıcı kip: boş bir kısayol yuvası varsa ona, yoksa seçili yuvaya konur.
		int slot = selected(all);
		for (int i = 0; i < 9; i++) if (all.getItem(i).isEmpty()) {
			slot = i;
			break;
		}
		ItemStack give = ((ItemStack) stack).copy();
		give.setCount(1);
		all.setItem(slot, give);
		selected(all, slot);
		mc().gameMode.handleCreativeModeItemAdd(give, 36 + slot);
		return true;
	}

	@Override public boolean holdsBlock() { return mc().player != null && mc().player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem; }

	@Override public BlockDef heldBlock() {
		if (!holdsBlock()) return null;
		return describe(((net.minecraft.world.item.BlockItem) mc().player.getMainHandItem().getItem()).getBlock().defaultBlockState());
	}

	/** Oyunun kendi "bloğa sağ tık" isteği, hedef hücrenin kendisine: boş hücreye tıklayınca oyun bloğu tam oraya koyar. */
	@Override public void useOn(int x, int y, int z, int face, double hy) {
		var p = mc().player;
		if (p == null || mc().gameMode == null) return;
		net.minecraft.core.Direction d = face == com.patron.pclient.builds.Boxes.UP ? net.minecraft.core.Direction.UP : face == com.patron.pclient.builds.Boxes.DOWN ? net.minecraft.core.Direction.DOWN
			: face == com.patron.pclient.builds.Boxes.NORTH ? net.minecraft.core.Direction.NORTH : face == com.patron.pclient.builds.Boxes.SOUTH ? net.minecraft.core.Direction.SOUTH
			: face == com.patron.pclient.builds.Boxes.WEST ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST;
		var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(x + 0.5, y + hy, z + 0.5), d, new BlockPos(x, y, z), false);
		//#if MC >= 1.19
		if (mc().gameMode.useItemOn(p, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction()) swing();
		//#elif MC >= 1.15
		//$ if (mc().gameMode.useItemOn(p, mc().level, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction()) swing();
		//#else
		//$ if (mc().gameMode.useItemOn(p, mc().level, net.minecraft.world.InteractionHand.MAIN_HAND, hit) == net.minecraft.world.InteractionResult.SUCCESS) swing();
		//#endif
	}

	/** Kolay yerleştirme: oyunun koyuşu gibi (komşular güncellenir, ses); consume ise oyuncunun envanterinden bir tane düşer. */
	@Override public void place(Object level, int x, int y, int z, Object state, Object stack, boolean consume) {
		ServerLevel l = (ServerLevel) level;
		BlockPos at = new BlockPos(x, y, z);
		var player = mc().player == null ? null : l.getServer().getPlayerList().getPlayer(mc().player.getUUID());
		if (player == null || !replaceable(l.getBlockState(at))) return;
		if (consume) {
			Inventory all = player.getInventory();
			int slot = -1;
			for (int i = 0; i < all.getContainerSize() && slot < 0; i++) if (same(all.getItem(i), stack)) slot = i;
			if (slot < 0) return;
			all.removeItem(slot, 1);
		}
		BlockState s = (BlockState) state;
		l.setBlock(at, s, 3);
		var sound = s.getSoundType();
		l.playSound(null, at, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
	}

	@Override public void turn(double dx, double dy) {
		if (mc().player != null) mc().player.turn(dx, dy);
	}

	@Override public Object level() {
		var server = mc().getSingleplayerServer();
		//#if MC >= 1.16
		return server == null || mc().level == null ? null : server.getLevel(mc().level.dimension());
		//#else
		//$ return server == null || mc().level == null ? null : server.getLevel(mc().level.dimension.getType());
		//#endif
	}

	@Override public void server(Runnable job) {
		var server = mc().getSingleplayerServer();
		if (server != null) server.execute(job);
	}

	@Override public Object at(Object level, int x, int y, int z) {
		ServerLevel l = (ServerLevel) level;
		BlockPos at = new BlockPos(x, y, z);
		return l.isInWorldBounds(at) && l.getWorldBorder().isWithinBounds(at) ? l.getBlockState(at) : null;
	}

	@Override public byte[] contents(Object level, int x, int y, int z) throws IOException {
		ServerLevel l = (ServerLevel) level;
		BlockEntity e = l.getBlockEntity(new BlockPos(x, y, z));
		if (e == null) return null;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		//#if MC >= 1.20.5
		NbtIo.writeCompressed(e.saveWithFullMetadata(l.registryAccess()), out);
		//#elif MC >= 1.18
		//$ NbtIo.writeCompressed(e.saveWithFullMetadata(), out);
		//#else
		//$ NbtIo.writeCompressed(e.save(new net.minecraft.nbt.CompoundTag()), out);
		//#endif
		return out.toByteArray();
	}

	@Override public void put(Object level, int x, int y, int z, Object state, byte[] contents) throws IOException {
		ServerLevel l = (ServerLevel) level;
		BlockPos at = new BlockPos(x, y, z);
		BlockState s = (BlockState) state;
		//#if MC >= 1.21.5
		l.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
		//#else
		//$ // Yan etkisiz koyma (kum düşmez, sandık içindekini saçmaz): bkz. QuietMixin. 2 oyunculara gönder, 16 komşuya sorma, 32 düşürme.
		//$ if (l.getBlockState(at) != s) l.removeBlockEntity(at);
		//$ quiet = true;
		//$ try {
		//$ 	l.setBlock(at, s, 2 | 16 | 32);
		//$ } finally {
		//$ 	quiet = false;
		//$ }
		//#endif
		BlockEntity e = contents == null ? null : l.getBlockEntity(at);
		if (e == null) return;
		//#if MC >= 1.20.3
		var tag = NbtIo.readCompressed(new ByteArrayInputStream(contents), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
		//#else
		//$ var tag = NbtIo.readCompressed(new ByteArrayInputStream(contents));
		//#endif
		//#if MC >= 1.21.6
		e.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, l.registryAccess(), tag));
		//#elif MC >= 1.20.5
		//$ e.loadWithComponents(tag, l.registryAccess());
		//#elif MC >= 1.17
		//$ e.load(tag);
		//#elif MC >= 1.16
		//$ e.load(s, tag);
		//#else
		//$ e.load(tag);
		//#endif
		e.setChanged();
		l.sendBlockUpdated(at, s, s, 2);
	}
}
