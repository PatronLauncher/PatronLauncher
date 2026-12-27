package com.patron.pclient.lf;

import com.patron.pclient.builds.BlockDef;
import com.patron.pclient.builds.LegacyBlocks;
import com.patron.pclient.platform.WorldPort;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;

/** Yapı atölyesinin 1.8.9/1.12.2 dünyasındaki blokları okuması ve oyuncunun kendi dünyasına koyması. Hayaletin çizimi alt sınıftadır. */
public abstract class WorldBlocks189 implements WorldPort {
	/** Sürümün en büyük blok kimliği. */
	//#if MC >= 1.12
	//$ static final int MAX_ID = 255;
	//#else
	static final int MAX_ID = 197;
	//#endif
	/** Blok koyulurken true: eski blok içini dökmez, yenisi kendiliğinden bir şey yapmaz, ışık hesaplanmaz (bkz. ChunkMixin, WorldMixin). Yalnızca sunucu iş parçacığında. */
	private static boolean quiet;

	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	public static boolean quiet(World world) { return quiet && !world.isClient; }

	@Override public boolean has(String name) { return LegacyBlocks.has(name, MAX_ID); }

	@Override public Object state(BlockDef def) {
		int id = LegacyBlocks.id(def, MAX_ID);
		return id < 0 ? null : raw(id >> 4 | (id & 15) << 12);
	}

	/** Dünyanın sakladığı nesnenin aynısı: merdivenin köşesi gibi hesaplanan özellikler yüzünden birden çok durum aynı sayıya gider. */
	private static BlockState raw(int id) {
		BlockState stored = Block.BLOCK_STATES.fromId((id & 4095) << 4 | id >> 12);
		return stored == null ? Block.getStateFromRawId(id) : stored;
	}

	@Override public BlockDef describe(Object state) {
		int raw = Block.getByBlockState((BlockState) state);
		return LegacyBlocks.state(raw & 4095, raw >> 12);
	}

	/** Geri almada bloğun kendisi gerekir: sayısal kimliği yazılır (bilinmeyen mod blokları da kaybolmaz). */
	@Override public String write(Object state) { return String.valueOf(Block.getByBlockState((BlockState) state)); }
	@Override public Object read(String text) { return raw(Integer.parseInt(text)); }

	/** Yeni sürümdeki adıyla verilen bloğun eşyası; eşyası yoksa null. isUnbreakable bu eşlemede "alt türleri var" demektir (renk, ağaç). */
	static ItemStack item(String name) {
		BlockState state = (BlockState) Ghost189.INSTANCE.state(BlockDef.parse(name));
		if (state == null) return null;
		Item item = Item.fromBlock(state.getBlock());
		if (missing(item)) item = state.getBlock().getDropItem(state, new Random(), 0);
		return missing(item) ? null : new ItemStack(item, 1, item.isUnbreakable() ? state.getBlock().getMeta(state) : 0);
	}

	private static boolean missing(Item item) {
		//#if MC >= 1.12
		//$ return item == null || Item.getRawId(item) == 0;
		//#else
		return item == null;
		//#endif
	}

	@Override public Object block(int x, int y, int z) {
		BlockPos at = new BlockPos(x, y, z);
		return mc().world == null || !mc().world.isLoaded(at, false) ? null : mc().world.getBlockState(at);
	}

	@Override public boolean open(Object state) {
		//#if MC >= 1.12
		//$ return ((BlockState) state).getBlock().getMaterial((BlockState) state).isReplaceable();
		//#else
		return ((BlockState) state).getBlock().getMaterial().isReplaceable();
		//#endif
	}

	private static java.util.List<ItemStack> main(net.minecraft.entity.player.PlayerInventory all) {
		//#if MC >= 1.12
		//$ return all.field_15082;
		//#else
		return java.util.Arrays.asList(all.main);
		//#endif
	}

	private static boolean none(ItemStack s) { return Stacks189.count(s) == 0; }
	@Override public int bottom() { return 0; }
	@Override public int top() { return 256; }

	@Override public int carried(Object stack) {
		if (mc().player == null) return 0;
		ItemStack want = (ItemStack) stack;
		int n = 0;
		for (ItemStack s : main(mc().player.inventory)) if (!none(s) && same(s, want)) n += Stacks189.count(s);
		return n;
	}

	/** Blok durumlarının model adları; oyun bunu her istekte baştan kurar, bu yüzden kaynaklar yenilenene dek saklanır. */
	private static Object mapped;
	private static java.util.Map<BlockState, net.minecraft.client.util.ModelIdentifier> models;

	@Override public String[] model(BlockDef def) {
		BlockState state = (BlockState) state(def);
		if (state == null) return null;
		net.minecraft.client.render.block.BlockModelShapes shapes = mc().getBlockRenderManager().getModels();
		if (shapes != mapped || models == null) {
			models = shapes.getBlockStateMapper().getBlockStateMap();
			mapped = shapes;
		}
		net.minecraft.client.util.ModelIdentifier id = models.get(state);
		return id == null ? null : new String[] {id.getNamespace() + ":" + id.getPath(), id.getVariant()};
	}

	@Override public boolean creative() { return mc().player != null && mc().player.abilities.creativeMode; }

	@Override public boolean select(Object stack) {
		if (mc().player == null) return false;
		ItemStack want = (ItemStack) stack;
		for (int i = 0; i < 9; i++) {
			ItemStack s = main(mc().player.inventory).get(i);
			if (!none(s) && same(s, want)) {
				mc().player.inventory.selectedSlot = i;
				return true;
			}
		}
		return false;
	}

	private static boolean same(ItemStack s, ItemStack want) {
		return s.getItem() == want.getItem() && (!want.getItem().isUnbreakable() || s.getData() == want.getData());
	}

	@Override public void swing() {
		if (mc().player == null) return;
		//#if MC >= 1.12
		//$ mc().player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
		//#else
		mc().player.swingHand();
		//#endif
	}

	/** Kısayol çubuğundaysa seçilir; envanterdeyse seçili yuvayla yer değiştirir (oyunun envanter tıklaması); yaratıcıda verilir. */
	@Override public boolean pick(Object stack) {
		MinecraftClient mc = mc();
		if (mc.player == null || mc.interactionManager == null) return false;
		if (select(stack)) return true;
		ItemStack want = (ItemStack) stack;
		java.util.List<ItemStack> main = main(mc.player.inventory);
		for (int i = 9; i < 36 && i < main.size(); i++) {
			if (none(main.get(i)) || !same(main.get(i), want)) continue;
			// Envanter ekranındaki yuva numaraları aynı; kip 2: kısayol yuvasıyla yer değiştir.
			//#if MC >= 1.12
			//$ mc.interactionManager.method_1224(mc.player.playerScreenHandler.syncId, i, mc.player.inventory.selectedSlot, net.minecraft.util.ItemAction.SWAP, mc.player);
			//#else
			mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, i, mc.player.inventory.selectedSlot, 2, mc.player);
			//#endif
			return true;
		}
		if (!creative()) return false;
		int slot = mc.player.inventory.selectedSlot;
		for (int i = 0; i < 9; i++) if (none(main.get(i))) {
			slot = i;
			break;
		}
		ItemStack give = want.copy();
		//#if MC >= 1.12
		//$ give.setCount(1);
		//#else
		give.count = 1;
		//#endif
		mc.player.inventory.setInvStack(slot, give);
		mc.player.inventory.selectedSlot = slot;
		mc.interactionManager.clickCreativeStack(give, 36 + slot);
		return true;
	}

	@Override public boolean holdsBlock() {
		ItemStack s = mc().player == null ? null : mc().player.inventory.getMainHandStack();
		return s != null && s.getItem() instanceof net.minecraft.item.BlockItem;
	}

	@Override public BlockDef heldBlock() {
		if (!holdsBlock()) return null;
		ItemStack s = mc().player.inventory.getMainHandStack();
		Block b = ((net.minecraft.item.BlockItem) s.getItem()).getBlock();
		return describe(b.stateFromData(s.getItem().getMeta(s.getData())));
	}

	/** Oyunun kendi "bloğa sağ tık" isteği, hedef hücrenin kendisine: boş hücreye tıklayınca oyun bloğu tam oraya koyar. */
	@Override public void useOn(int x, int y, int z, int face, double hy) {
		MinecraftClient mc = mc();
		if (mc.player == null || mc.interactionManager == null || mc.world == null) return;
		net.minecraft.util.math.Direction d = face == com.patron.pclient.builds.Boxes.UP ? net.minecraft.util.math.Direction.UP : face == com.patron.pclient.builds.Boxes.DOWN ? net.minecraft.util.math.Direction.DOWN
			: face == com.patron.pclient.builds.Boxes.NORTH ? net.minecraft.util.math.Direction.NORTH : face == com.patron.pclient.builds.Boxes.SOUTH ? net.minecraft.util.math.Direction.SOUTH
			: face == com.patron.pclient.builds.Boxes.WEST ? net.minecraft.util.math.Direction.WEST : net.minecraft.util.math.Direction.EAST;
		//#if MC >= 1.12
		//$ if (mc.interactionManager.method_13842(mc.player, mc.world, new BlockPos(x, y, z), d, new net.minecraft.util.math.Vec3d(x + 0.5, y + hy, z + 0.5), net.minecraft.util.Hand.MAIN_HAND) == net.minecraft.util.ActionResult.SUCCESS)
		//$ 	swing();
		//#else
		if (mc.interactionManager.onRightClick(mc.player, mc.world, mc.player.inventory.getMainHandStack(), new BlockPos(x, y, z), d, new net.minecraft.util.math.Vec3d(x + 0.5, y + hy, z + 0.5)))
			swing();
		//#endif
	}

	/** Sunucu iş parçacığında: oyuncu koymuş gibi (komşular güncellenir, ses çıkar), hayatta kipinde envanterden bir tane eksilir. */
	@Override public void place(Object level, int x, int y, int z, Object state, Object stack, boolean consume) {
		World w = (World) level;
		BlockPos at = new BlockPos(x, y, z);
		//#if MC >= 1.12
		//$ if (!open(w.getBlockState(at))) return;
		//#else
		if (!w.getBlockState(at).getBlock().isReplaceable(w, at)) return;
		//#endif
		if (consume) {
			if (mc().getServer() == null || mc().player == null) return;
			net.minecraft.entity.player.ServerPlayerEntity p = mc().getServer().getPlayerManager().getPlayer(mc().player.getUuid());
			if (p == null) return;
			ItemStack want = (ItemStack) stack;
			int slot = -1;
			java.util.List<ItemStack> main = main(p.inventory);
			for (int i = 0; i < main.size() && slot < 0; i++) if (!none(main.get(i)) && same(main.get(i), want)) slot = i;
			if (slot < 0) return;
			p.inventory.takeInvStack(slot, 1);
		}
		BlockState s = (BlockState) state;
		w.setBlockState(at, s, 3);
		//#if MC >= 1.12
		//$ net.minecraft.sound.BlockSoundGroup sound = s.getBlock().getSoundGroup();
		//$ w.playSound(null, x + 0.5, y + 0.5, z + 0.5, sound.method_4194(), net.minecraft.client.sound.SoundCategory.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
		//#else
		Block.Sound sound = s.getBlock().sound;
		w.playSound(x + 0.5, y + 0.5, z + 0.5, sound.getSound(), (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8f);
		//#endif
	}

	@Override public void turn(double dx, double dy) {
		// Oyunun fare dönüşü yukarıyı artı sayar.
		if (mc().player != null) mc().player.increaseTransforms((float) dx, (float) -dy);
	}

	@Override public Object level() { return mc().world == null || mc().getServer() == null ? null : mc().getServer().getWorld(mc().player.dimension); }

	@Override public void server(Runnable job) {
		if (mc().getServer() != null) mc().getServer().submit(job);
	}

	@Override public Object at(Object level, int x, int y, int z) {
		World w = (World) level;
		BlockPos at = new BlockPos(x, y, z);
		return y >= 0 && y < 256 && w.getWorldBorder().contains(at) ? w.getBlockState(at) : null;
	}

	@Override public byte[] contents(Object level, int x, int y, int z) throws IOException {
		BlockEntity e = ((World) level).getBlockEntity(new BlockPos(x, y, z));
		if (e == null) return null;
		NbtCompound nbt = new NbtCompound();
		e.toNbt(nbt);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		NbtIo.writeCompressed(nbt, out);
		return out.toByteArray();
	}

	/**
	 * 1.8.9 ışığı her blokta yeniden hesaplar; büyük yapıda dakikalar sürer. Onun yerine bloklar konurken ışığa dokunulmaz (ChunkMixin,
	 * WorldMixin), sonunda alanın ışığı silinip bir kez hesaplanır ve oyunculara yeniden gönderilir.
	 */
	@Override public Relight relight(Object level, int[] box) { return box[0] > box[3] ? null : new Light((World) level, box); }

	private static void update(World w, BlockPos at) {
		//#if MC >= 1.12
		//$ BlockState s = w.getBlockState(at);
		//$ w.method_11481(at, s, s, 2);
		//#else
		w.onBlockUpdate(at);
		//#endif
	}

	private static final class Light implements Relight {
		private static final int SPREAD = 15;
		private final World world;
		private final int x1, y1, z1, x2, y2, z2, columns;
		private int stage, at;

		Light(World world, int[] box) {
			this.world = world;
			x1 = box[0];
			y1 = box[1];
			z1 = box[2];
			x2 = box[3];
			y2 = box[4];
			z2 = box[5];
			columns = (x2 - x1 + 2) * (z2 - z1 + 2);
		}

		@Override public float part() { return stage == 0 ? 0 : stage == 1 ? at / (float) columns : 1; }

		@Override public boolean step(long until) {
			while (System.nanoTime() < until) {
				if (stage == 0) {
					if (chunk(x1, z1, x2, z2)) continue;
				} else if (stage == 1) {
					// Alanın bir blok çevresi de: oraya artık ulaşmayan ışık geri çekilir.
					int x = x1 - 1 + at / (z2 - z1 + 2), z = z1 - 1 + at % (z2 - z1 + 2);
					for (int y = Math.min(255, y2); y >= 0; y--) world.method_8568(new BlockPos(x, y, z));
					if (++at < columns) continue;
				} else if (chunk(x1 - SPREAD, z1 - SPREAD, x2 + SPREAD, z2 + SPREAD)) continue;
				at = 0;
				if (++stage == 3) return true;
			}
			return false;
		}

		/** Sıradaki bölge; daha varsa true. */
		private boolean chunk(int ax, int az, int bx, int bz) {
			int cx = ax >> 4, cz = az >> 4, nx = (bx - 1 >> 4) - cx + 1, nz = (bz - 1 >> 4) - cz + 1;
			Chunk c = world.getChunk(cx + at % nx, cz + at / nx);
			if (stage == 0) clear(c);
			else send(c);
			return ++at < nx * nz;
		}

		/** Gökyüzü ışığı yapının altında da silinir; calculateSkyLight güneşi doğrudan gören yerleri geri koyar. */
		private void clear(Chunk c) {
			//#if MC >= 1.12
			//$ boolean sky = world.dimension.isOverworld();
			//#else
			boolean sky = !world.dimension.hasNoSkylight();
			//#endif
			for (int x = Math.max(x1, c.chunkX << 4); x < Math.min(x2, (c.chunkX << 4) + 16); x++)
				for (int z = Math.max(z1, c.chunkZ << 4); z < Math.min(z2, (c.chunkZ << 4) + 16); z++)
					for (int y = 0; y < Math.min(256, y2); y++) {
						ChunkSection s = c.getBlockStorage()[y >> 4];
						if (s == null) continue;
						if (sky) s.setSkyLight(x & 15, y & 15, z & 15, 0);
						if (y >= y1) s.setBlockLight(x & 15, y & 15, z & 15, 0);
					}
			c.calculateSkyLight();
		}

		/** 64 değişiklikten sonra oyun bölgeyi ışığıyla birlikte yeniden gönderir. */
		private void send(Chunk c) {
			int low = Math.max(0, y1 - SPREAD >> 4), high = Math.min(15, y2 + SPREAD >> 4);
			for (int i = 0; i < 64; i++) update(world, new BlockPos((c.chunkX << 4) + (i & 7), low << 4, (c.chunkZ << 4) + (i >> 3)));
			for (int s = low + 1; s <= high; s++) update(world, new BlockPos(c.chunkX << 4, s << 4, c.chunkZ << 4));
		}
	}

	@Override public void put(Object level, int x, int y, int z, Object state, byte[] contents) throws IOException {
		World w = (World) level;
		BlockPos at = new BlockPos(x, y, z);
		BlockState s = (BlockState) state;
		if (w.getBlockState(at).getBlock() != s.getBlock()) w.removeBlockEntity(at);
		quiet = true;
		try {
			//#if MC >= 1.12
			//$ // 16: gözlemciler tetiklenmesin.
			//$ w.setBlockState(at, s, 2 | 16);
			//#else
			w.setBlockState(at, s, 2);
			//#endif
		} finally {
			quiet = false;
		}
		BlockEntity e = contents == null ? null : w.getBlockEntity(at);
		if (e == null) return;
		e.fromNbt(NbtIo.readCompressed(new ByteArrayInputStream(contents)));
		e.markDirty();
		update(w, at);
	}
}
