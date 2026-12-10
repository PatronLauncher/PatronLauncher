package com.patron.pclient.modules;

import com.patron.pclient.gui.Theme;
import com.patron.pclient.lf.Gfx189;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.ChoiceSetting;
import com.patron.pclient.module.setting.SliderSetting;
import com.patron.pclient.platform.Gfx;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.material.Material;
import net.minecraft.block.material.MaterialColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Arrays;

/**
 * Köşede harita: yüklü parçaların üst bloklarından harita renkleriyle çizilir. Doku her tikte birkaç satır
 * güncellenir; tam tur bitince gösterilen harita değişir (takılma olmaz). Diğer sürümlerle aynı ayarlar.
 */
public final class MinimapModule extends HudModule {
	private static final int TEX = 128, VISIBLE = 90;
	/** Harita rengi parlaklıkları (Minecraft'ın sırası): düşük, normal, yüksek. */
	private static final int LOW = 0, NORMAL = 1, HIGH = 2;
	private static final Identifier ID = new Identifier("pclient", "minimap");
	public final SliderSetting size = add(new SliderSetting("size", "setting.mapSize", 96, 64, 160, 4, "%.0f"));
	public final ChoiceSetting zoom = add(new ChoiceSetting("zoom", "setting.mapZoom", "near", Arrays.asList("near", "far")));
	public final BoolSetting rotate = add(new BoolSetting("rotate", "setting.rotateWithPlayer", true));
	public final BoolSetting players = add(new BoolSetting("players", "setting.showPlayers", true));
	public final BoolSetting waypoints = add(new BoolSetting("waypoints", "setting.showWaypoints", true));
	public final BoolSetting coords = add(new BoolSetting("coords", "setting.showCoords", true));
	public final BoolSetting north = add(new BoolSetting("north", "setting.showNorth", true));

	private NativeImageBackedTexture texture;
	private final int[] back = new int[TEX * TEX];
	private final int[] prevHeight = new int[TEX];
	private int passX, passZ, passScale, row = TEX;
	private int shownX, shownZ, shownScale = 1;
	private boolean ready, pending;
	private ClientWorld lastLevel;

	public MinimapModule() { super("minimap", Category.HUD, "map", false, 0.996, 0.01); }

	private static int floor(double v) { return (int) Math.floor(v); }

	@Override public void tick() {
		MinecraftClient mc = MinecraftClient.getInstance();
		ClientWorld level = mc.world;
		if (level == null || mc.player == null) return;
		if (level != lastLevel) {
			lastLevel = level;
			ready = pending = false;
			row = TEX;
		}
		if (row >= TEX && !pending) {
			passX = floor(mc.player.x);
			passZ = floor(mc.player.z);
			passScale = zoom.is("far") ? 2 : 1;
			row = 0;
		}
		if (row >= TEX) return;
		boolean ceiling = level.dimension.hasNoSkylight();
		int rows = ceiling ? 8 : 16, startY = floor(mc.player.y) + 2;
		for (int n = 0; n < rows && row < TEX; n++, row++) scanRow(level, row, ceiling, startY);
		if (row >= TEX) pending = true;
	}

	private static Material material(BlockState s) {
		//#if MC >= 1.12
		//$ return s.getMaterial();
		//#else
		return s.getBlock().getMaterial();
		//#endif
	}

	private static MaterialColor mapColor(ClientWorld level, BlockState s, BlockPos pos) {
		Block b = s.getBlock();
		//#if MC >= 1.12
		//$ return b.getMaterialColor(s, level, pos);
		//#else
		return b.getMaterialColor(s);
		//#endif
	}

	private void scanRow(ClientWorld level, int j, boolean ceiling, int startY) {
		int bz = passZ + (j - TEX / 2) * passScale;
		for (int i = 0; i < TEX; i++) {
			int bx = passX + (i - TEX / 2) * passScale;
			if (level.getChunk(bx >> 4, bz >> 4).isEmpty()) {
				back[j * TEX + i] = 0xFF101216;
				prevHeight[i] = Integer.MIN_VALUE;
				continue;
			}
			int y = ceiling ? scanDown(level, bx, startY, bz) : level.getTopPosition(new BlockPos(bx, 0, bz)).getY() - 1;
			BlockPos pos = new BlockPos(bx, y, bz);
			BlockState s = level.getBlockState(pos);
			MaterialColor color = mapColor(level, s, pos);
			if (color == MaterialColor.AIR && y > 0) {
				pos = pos.down();
				y--;
				s = level.getBlockState(pos);
				color = mapColor(level, s, pos);
			}
			int b = NORMAL;
			if (material(s) == Material.WATER) {
				int depth = 0;
				while (depth < 12 && material(level.getBlockState(new BlockPos(bx, y - depth - 1, bz))) == Material.WATER) depth++;
				b = depth > 7 ? LOW : depth > 3 ? NORMAL : HIGH;
			} else if (prevHeight[i] != Integer.MIN_VALUE && j > 0) {
				b = y > prevHeight[i] ? HIGH : y < prevHeight[i] ? LOW : NORMAL;
			}
			prevHeight[i] = y;
			back[j * TEX + i] = color == MaterialColor.AIR ? 0xFF101216 : color.getRenderColor(b) | 0xFF000000;
		}
	}

	/** Tavanlı boyutlar (Nether): oyuncunun biraz üstünden aşağı inip ilk dolu bloğu bulur. */
	private int scanDown(ClientWorld level, int x, int startY, int z) {
		boolean air = false;
		for (int y = startY, end = Math.max(0, startY - 40); y > end; y--) {
			if (material(level.getBlockState(new BlockPos(x, y, z))) == Material.AIR) air = true;
			else if (air) return y;
		}
		return startY;
	}

	private void publish() {
		System.arraycopy(back, 0, texture.getPixels(), 0, back.length);
		texture.upload();
		shownX = passX;
		shownZ = passZ;
		shownScale = passScale;
		ready = true;
	}

	private void ensureTexture() {
		if (texture != null) return;
		texture = new NativeImageBackedTexture(TEX, TEX);
		MinecraftClient.getInstance().getTextureManager().loadTexture(ID, texture);
	}

	@Override protected void draw(Gfx g, boolean preview) {
		MinecraftClient mc = MinecraftClient.getInstance();
		int s = (int) Math.round(size.get());
		w = s;
		h = s + (coords.on() ? 12 : 0);
		Theme.hudBox(g, -1, -1, s + 1, s + 1);
		g.outline(-1, -1, s + 2, s + 2, Theme.withAlpha(Theme.accent(), 0xC0));
		PlayerEntity p = mc.player;
		boolean live = !preview && p != null && mc.world != null;
		if (live) {
			ensureTexture();
			if (pending) {
				publish();
				pending = false;
			}
		}
		float yaw = live ? p.yaw : 200f;
		double angle = rotate.on() ? Math.toRadians(-yaw - 180) : 0;
		float px = s / (float) VISIBLE;
		g.scissor(0, 0, s, s);
		g.fill(0, 0, s, s, 0xFF101216);
		if (live && ready) {
			double ox = (p.x - (shownX + 0.5)) / shownScale, oz = (p.z - (shownZ + 0.5)) / shownScale;
			g.push();
			g.translate(s / 2f, s / 2f);
			g.rotate((float) angle);
			g.scale(px, px);
			g.translate((float) (-TEX / 2.0 - ox), (float) (-TEX / 2.0 - oz));
			Gfx189.blit(ID, 0, 0, 0f, 0f, TEX, TEX, TEX, TEX, TEX, TEX);
			g.pop();
			if (players.on() || waypoints.on()) markers(g, s, px, angle, p);
		} else if (!live) {
			for (int i = 0; i < 6; i++) for (int j = 0; j < 6; j++)
				g.fill(i * s / 6, j * s / 6, (i + 1) * s / 6, (j + 1) * s / 6, (i + j) % 3 == 0 ? 0xFF4E7A35 : (i * j) % 4 == 1 ? 0xFF3A5FCD : 0xFF5F8F3E);
		}
		g.push();
		g.translate(s / 2f, s / 2f);
		if (!rotate.on()) g.rotate((float) Math.toRadians(yaw + 180));
		for (int i = 0; i < 4; i++) g.fill(-i, -3 + i, i + 1, -2 + i, 0xFFFFFFFF);
		g.fill(-3, 1, 4, 2, 0xFFFFFFFF);
		g.pop();
		g.endScissor();
		if (north.on()) {
			double na = rotate.on() ? angle : 0;
			float r = s / 2f - 6;
			int nx = Math.round(s / 2f + r * (float) Math.sin(na)), ny = Math.round(s / 2f - r * (float) Math.cos(na));
			g.fill(nx - 4, ny - 5, nx + 4, ny + 5, 0xC0000000);
			g.text("N", nx - 2, ny - 4, Theme.accent(), false);
		}
		if (coords.on()) {
			String c = live ? floor(p.x) + ", " + floor(p.y) + ", " + floor(p.z) : "128, 64, -340";
			g.text(c, (s - mc.textRenderer.getStringWidth(c)) / 2, s + 3, color.get(), true);
		}
	}

	private void markers(Gfx g, int s, float px, double angle, PlayerEntity p) {
		double sin = Math.sin(angle), cos = Math.cos(angle);
		int scale = shownScale;
		if (players.on()) for (PlayerEntity other : MinecraftClient.getInstance().world.playerEntities) {
			if (other == p) continue;
			dot(g, s, px, sin, cos, (other.x - p.x) / scale, (other.z - p.z) / scale, 0xFFFFFFFF, 1);
		}
		if (waypoints.on()) {
			String dim = Waypoints.dimension();
			for (Waypoints.Waypoint w : Waypoints.current())
				if (w.visible && w.dimension.equals(dim))
					dot(g, s, px, sin, cos, (w.x + 0.5 - p.x) / scale, (w.z + 0.5 - p.z) / scale, w.color, 2);
		}
	}

	private void dot(Gfx g, int s, float px, double sin, double cos, double dx, double dz, int color, int r) {
		double x = (dx * cos - dz * sin) * px + s / 2.0, y = (dx * sin + dz * cos) * px + s / 2.0;
		int ix = (int) Math.round(Math.max(r + 1, Math.min(s - r - 2, x))), iy = (int) Math.round(Math.max(r + 1, Math.min(s - r - 2, y)));
		g.fill(ix - r - 1, iy - r - 1, ix + r + 2, iy + r + 2, 0xC0000000);
		g.fill(ix - r, iy - r, ix + r + 1, iy + r + 1, color);
	}
}
