package com.patron.pclient.fabric;

//#if MC >= 26.3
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
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.TagValueInput;

/** Yapı atölyesinin dünyadaki blokları okuması ve oyuncunun kendi dünyasına koyması. Hayaletin çizimi alt sınıftadır. */
abstract class WorldBlocks implements WorldPort {
	private static Minecraft mc() { return Minecraft.getInstance(); }

	@Override public boolean has(String name) {
		Identifier id = Identifier.tryParse(name);
		return id != null && BuiltInRegistries.BLOCK.containsKey(id);
	}

	@Override public Object state(BlockDef def) {
		BlockState state = BuiltInRegistries.BLOCK.getValue(Identifier.parse(def.id())).defaultBlockState();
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

	@Override public boolean open(Object state) { return ((BlockState) state).canBeReplaced(); }
	@Override public int bottom() { return mc().level == null ? 0 : mc().level.getMinY(); }
	@Override public int top() { return mc().level == null ? 256 : mc().level.getMinY() + mc().level.getHeight(); }

	@Override public int carried(Object stack) {
		if (mc().player == null) return 0;
		Inventory all = mc().player.getInventory();
		int n = 0;
		for (int i = 0; i < all.getContainerSize(); i++) if (all.getItem(i).is(((ItemStack) stack).getItem())) n += all.getItem(i).getCount();
		return n;
	}

	@Override public boolean creative() { return mc().player != null && mc().player.getAbilities().instabuild; }

	@Override public boolean select(Object stack) {
		if (mc().player == null) return false;
		Inventory all = mc().player.getInventory();
		for (int i = 0; i < 9; i++) {
			if (!all.getItem(i).is(((ItemStack) stack).getItem())) continue;
			all.setSelectedSlot(i);
			return true;
		}
		return false;
	}

	/** Kısayol çubuğundaysa seçilir; envanterdeyse seçili yuvayla yer değiştirir (oyunun envanter tıklaması); yaratıcıda verilir. */
	@Override public boolean pick(Object stack) {
		var p = mc().player;
		if (p == null || mc().gameMode == null) return false;
		if (select(stack)) return true;
		Inventory all = p.getInventory();
		net.minecraft.world.item.Item item = ((ItemStack) stack).getItem();
		for (int i = 9; i < 36; i++) {
			if (!all.getItem(i).is(item)) continue;
			mc().gameMode.handleContainerInput(p.inventoryMenu.containerId, i, all.getSelectedSlot(), net.minecraft.world.inventory.ContainerInput.SWAP, p);
			return true;
		}
		if (!creative()) return false;
		// Yaratıcı kip: boş bir kısayol yuvası varsa ona, yoksa seçili yuvaya konur.
		int slot = all.getSelectedSlot();
		for (int i = 0; i < 9; i++) if (all.getItem(i).isEmpty()) {
			slot = i;
			break;
		}
		ItemStack give = ((ItemStack) stack).copyWithCount(1);
		all.setItem(slot, give);
		all.setSelectedSlot(slot);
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
		if (mc().gameMode.useItemOn(p, net.minecraft.world.InteractionHand.MAIN_HAND, hit).consumesAction()) swing();
	}

	@Override public void swing() {
		if (mc().player == null) return;
		//#if MC >= 26.3
		mc().player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
		//#else
		//$ mc().player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
		//#endif
	}

	/** Kolay yerleştirme: oyunun koyuşu gibi (komşular güncellenir, ses); consume ise oyuncunun envanterinden bir tane düşer. */
	@Override public void place(Object level, int x, int y, int z, Object state, Object stack, boolean consume) {
		ServerLevel l = (ServerLevel) level;
		BlockPos at = new BlockPos(x, y, z);
		var player = mc().player == null ? null : l.getServer().getPlayerList().getPlayer(mc().player.getUUID());
		if (player == null || !l.getBlockState(at).canBeReplaced()) return;
		if (consume) {
			Inventory all = player.getInventory();
			int slot = -1;
			for (int i = 0; i < all.getContainerSize() && slot < 0; i++) if (all.getItem(i).is(((ItemStack) stack).getItem())) slot = i;
			if (slot < 0) return;
			all.removeItem(slot, 1);
		}
		BlockState s = (BlockState) state;
		l.setBlock(at, s, Block.UPDATE_ALL);
		var sound = s.getSoundType();
		l.playSound(null, at, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
	}

	@Override public void turn(double dx, double dy) {
		if (mc().player != null) mc().player.turn(dx, dy);
	}

	@Override public Object level() {
		var server = mc().getSingleplayerServer();
		return server == null || mc().level == null ? null : server.getLevel(mc().level.dimension());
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
		NbtIo.writeCompressed(e.saveWithFullMetadata(l.registryAccess()), out);
		return out.toByteArray();
	}

	@Override public void put(Object level, int x, int y, int z, Object state, byte[] contents) throws IOException {
		ServerLevel l = (ServerLevel) level;
		BlockPos at = new BlockPos(x, y, z);
		BlockState s = (BlockState) state;
		l.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
		BlockEntity e = contents == null ? null : l.getBlockEntity(at);
		if (e == null) return;
		e.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, l.registryAccess(), NbtIo.readCompressed(new ByteArrayInputStream(contents), NbtAccounter.unlimitedHeap())));
		e.setChanged();
		l.sendBlockUpdated(at, s, s, Block.UPDATE_CLIENTS);
	}
}
//#endif
