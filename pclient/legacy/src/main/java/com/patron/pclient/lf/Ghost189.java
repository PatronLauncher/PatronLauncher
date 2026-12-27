package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.builds.Boxes;
import com.patron.pclient.builds.Eye;
import com.patron.pclient.builds.Ghost;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.level.LevelGeneratorType;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Hayalet yapının 1.8.9 ve 1.12.2'deki çizimi (bkz. 26.3'teki Ghost26): oyunun kendi blok çizicisiyle hazırlanır, varlıklardan sonra önce
 * yalnızca derinlik sonra renk olarak çizilir. Bloklar eski sayısal karşılıklarıyla, olmayanlar en yakın benzeriyle gösterilir.
 */
public final class Ghost189 extends WorldBlocks189 {
	public static final Ghost189 INSTANCE = new Ghost189();
	private static final float ALPHA = 0.72f;

	/** solid: katı ve oyuklu bloklar; clear: boyalı cam, su, buz. Biri boş olabilir. */
	private static final class Mesh {
		VertexBuffer solid, clear;
	}

	private final BufferBuilder solidBytes = new BufferBuilder(1 << 18), clearBytes = new BufferBuilder(1 << 16);
	/** Düz renkli kutuların ve blok çizgilerinin tamponu: gerektikçe büyütülür (bkz. boxes). */
	private BufferBuilder boxBytes = new BufferBuilder(1 << 16);
	private int boxCapacity = 1 << 16;
	private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

	private Ghost189() {}

	/** Kaynaklar yenilenince blok modelleri yeniden oluşur. */
	@Override public Object models() { return MinecraftClient.getInstance().getBlockRenderManager().getModels().getBakedModel(Blocks.STONE.getDefaultState()); }

	@Override public Object mesh(Ghost ghost, int x, int y, int z) {
		MinecraftClient mc = MinecraftClient.getInstance();
		BlockRenderManager blocks = mc.getBlockRenderManager();
		View view = new View(ghost, mc);
		solidBytes.begin(GL11.GL_QUADS, VertexFormats.BLOCK);
		clearBytes.begin(GL11.GL_QUADS, VertexFormats.BLOCK);
		for (int by = y; by < y + 16; by++)
			for (int bz = z; bz < z + 16; bz++)
				for (int bx = x; bx < x + 16; bx++) {
					BlockState state = (BlockState) ghost.state(bx, by, bz);
					if (state == null || state.getBlock() == Blocks.AIR) continue;
					BlockPos at = new BlockPos(bx, by, bz);
					//#if MC >= 1.12
					//$ net.minecraft.block.BlockRenderType type = state.getBlock().getRenderType(state);
					//$ boolean drawn = type == net.minecraft.block.BlockRenderType.MODEL || type == net.minecraft.block.BlockRenderType.LIQUID;
					//#else
					int type = state.getBlock().getBlockType();
					boolean drawn = type == 1 || type == 3;
					//#endif
					if (drawn) blocks.renderBlock(state, at, view, state.getBlock().getRenderLayerType() == RenderLayer.TRANSLUCENT ? clearBytes : solidBytes);
					else box(state, view, at, blocks.getModels().getParticleSprite(state));
				}
		solidBytes.end();
		clearBytes.end();
		if (solidBytes.getVertexCount() + clearBytes.getVertexCount() == 0) return null;
		Mesh m = new Mesh();
		m.solid = upload(solidBytes);
		m.clear = upload(clearBytes);
		return m;
	}

	/** Modeli olmayan blok (sandık, tabela, kafa…): biçimi kadar kutu. */
	private void box(BlockState state, View view, BlockPos at, Sprite sprite) {
		Block b = state.getBlock();
		//#if MC >= 1.12
		//$ net.minecraft.util.math.Box o = b.getCollisionBox(state, view, at);
		//$ double x1 = o.minX, y1 = o.minY, z1 = o.minZ, x2 = o.maxX, y2 = o.maxY, z2 = o.maxZ;
		//#else
		b.setBoundingBox(view, at);
		double x1 = b.getMinX(), y1 = b.getMinY(), z1 = b.getMinZ(), x2 = b.getMaxX(), y2 = b.getMaxY(), z2 = b.getMaxZ();
		//#endif
		Boxes.emit(x1, y1, z1, x2, y2, z2, at.getX(), at.getY(), at.getZ(), (px, py, pz, u, v, shade) ->
			solidBytes.vertex(px, py, pz).color(shade, shade, shade, 1f).texture(sprite.getFrameU(u * 16), sprite.getFrameV(v * 16)).texture2(240, 240).next());
	}

	/** Düz renkli kutular; kar dokusunun ortasıyla boyanır. */
	@Override public Object boxes(List<Boxes.Box> boxes) {
		Sprite white = MinecraftClient.getInstance().getBlockRenderManager().getModels().getParticleSprite(Blocks.SNOW.getDefaultState());
		// 1.8.9'un tamponu tek tek yazılan köşelerde büyümez: kutu başına en çok 6 yüz × 4 köşe × 7 sayı yer önceden ayrılır.
		int need = boxes.size() * 6 * 4 * 7 + 1024;
		if (need > boxCapacity) {
			boxCapacity = Integer.highestOneBit(need - 1) << 1;
			boxBytes = new BufferBuilder(boxCapacity);
		}
		final BufferBuilder out = boxBytes;
		out.begin(GL11.GL_QUADS, VertexFormats.BLOCK);
		Boxes.emit(boxes, (x, y, z, r, g, b, a) ->
			out.vertex(x, y, z).color(r / 255f, g / 255f, b / 255f, a / 255f * ALPHA).texture(white.getFrameU(8), white.getFrameV(8)).texture2(240, 240).next());
		out.end();
		Mesh m = new Mesh();
		m.clear = upload(out);
		return m.clear == null ? null : m;
	}

	private static VertexBuffer upload(BufferBuilder bytes) {
		if (bytes.getVertexCount() == 0) return null;
		VertexBuffer out = new VertexBuffer(VertexFormats.BLOCK);
		out.data(bytes.getByteBuffer());
		return out;
	}

	@Override public void free(Object mesh) {
		Mesh m = (Mesh) mesh;
		if (m.solid != null) m.solid.delete();
		if (m.clear != null) m.clear.delete();
	}

	/** Dünya çiziminin içinde, varlıklardan hemen sonra (kamera dönüşümü uygulanmış; başlangıç noktası oyuncunun ayağı). */
	public static void draw(float tickDelta) {
		// Birden çok yapı: her biri kendi yerinde çizilir.
		for (Ghost g : Ghost.all()) draw(tickDelta, g);
	}

	private static void draw(float tickDelta, Ghost g) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Entity e = mc.getCameraEntity();
		if (e == null || mc.world == null) return;
		double ox = e.prevTickX + (e.x - e.prevTickX) * tickDelta, oy = e.prevTickY + (e.y - e.prevTickY) * tickDelta, oz = e.prevTickZ + (e.z - e.prevTickZ) * tickDelta;
		// Gözün yeri ve yönü dönüşümün kendisinden okunur: üçüncü şahıs ve sallanma da içindedir.
		float[] m = matrix(GL11.GL_MODELVIEW_MATRIX), p = matrix(GL11.GL_PROJECTION_MATRIX);
		double cx = ox - (m[0] * m[12] + m[1] * m[13] + m[2] * m[14]), cy = oy - (m[4] * m[12] + m[5] * m[13] + m[6] * m[14]), cz = oz - (m[8] * m[12] + m[9] * m[13] + m[10] * m[14]);
		g.prepare(cx, cy, cz);
		List<Object> meshes = g.visible(new Eye(cx, cy, cz, -m[2], -m[6], -m[10], m[1], m[5], m[9], 1 / p[5], p[5] / p[0]));
		if (meshes.isEmpty()) return;

		mc.gameRenderer.disableLightmap();
		DiffuseLighting.disable();
		GlStateManager.disableFog();
		GlStateManager.enableCull();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		GlStateManager.enablePolyOffset();
		GlStateManager.polygonOffset(-1f, -10f);
		mc.getTextureManager().bindTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEX);
		GlStateManager.pushMatrix();
		GL11.glTranslated(g.x - ox, g.y - oy, g.z - oz);
		GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
		GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
		GLX.gl13ClientActiveTexture(GLX.textureUnit);
		GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);

		GlStateManager.enableAlphaTest();
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.3f);
		GlStateManager.disableBlend();
		GlStateManager.colorMask(false, false, false, false);
		for (Object o : meshes) draw(((Mesh) o).solid);
		GlStateManager.colorMask(true, true, true, true);
		GlStateManager.depthMask(false);
		GlStateManager.enableBlend();
		// Renk sabit renkle çarpılır: hafif mavi ve yarı saydam (yeni sürümlerdekiyle aynı karışım).
		GL14.glBlendColor(0.86f * ALPHA, 0.95f * ALPHA, ALPHA, ALPHA);
		GlStateManager.blendFunc(GL11.GL_CONSTANT_COLOR, GL11.GL_ONE_MINUS_CONSTANT_ALPHA);
		for (Object o : meshes) draw(((Mesh) o).solid);
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.01f);
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		for (Object o : meshes) draw(((Mesh) o).clear);

		GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
		GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
		GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
		GLX.gl15BindBuffer(GLX.arrayBuffer, 0);
		GlStateManager.popMatrix();
		GlStateManager.depthMask(true);
		GlStateManager.disableBlend();
		GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
		GlStateManager.polygonOffset(0f, 0f);
		GlStateManager.disablePolyOffset();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableFog();
		// Köşe renkleri geçerli rengi değiştirir; Minecraft'ın hatırladığıyla aynı olsun.
		GL11.glColor4f(1f, 1f, 1f, 1f);
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	private static void draw(VertexBuffer b) {
		if (b == null) return;
		int stride = VertexFormats.BLOCK.getVertexSize();
		b.bind();
		GL11.glVertexPointer(3, GL11.GL_FLOAT, stride, 0L);
		GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, stride, 12L);
		GL11.glTexCoordPointer(2, GL11.GL_FLOAT, stride, 16L);
		b.draw(GL11.GL_QUADS);
	}

	private static float[] matrix(int which) {
		MATRIX.clear();
		GL11.glGetFloat(which, MATRIX);
		float[] out = new float[16];
		MATRIX.get(out);
		return out;
	}

	/** Yapıyı oyunun blok çizicisine dünya gibi gösterir: yerler yapının köşesine göre, ışık her yerde tam. */
	private static final class View implements BlockView {
		private final Ghost ghost;
		private final MinecraftClient mc;

		View(Ghost ghost, MinecraftClient mc) {
			this.ghost = ghost;
			this.mc = mc;
		}

		@Override public BlockState getBlockState(BlockPos p) {
			Object s = ghost.state(p.getX(), p.getY(), p.getZ());
			return s == null ? Blocks.AIR.getDefaultState() : (BlockState) s;
		}

		@Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
		@Override public int getLight(BlockPos p, int min) { return 0xF000F0; }
		@Override public boolean isAir(BlockPos p) {
			//#if MC >= 1.12
			//$ return getBlockState(p).getBlock().getMaterial(getBlockState(p)) == Material.AIR;
			//#else
			return getBlockState(p).getBlock().getMaterial() == Material.AIR;
			//#endif
		}
		@Override public Biome getBiome(BlockPos p) { return mc.world.getBiome(p.add(ghost.x, ghost.y, ghost.z)); }
		//#if MC < 1.12
		@Override public boolean isEmpty() { return false; }
		//#endif
		@Override public int getStrongRedstonePower(BlockPos p, Direction d) { return 0; }
		@Override public LevelGeneratorType getGeneratorType() { return LevelGeneratorType.DEFAULT; }
	}
}
