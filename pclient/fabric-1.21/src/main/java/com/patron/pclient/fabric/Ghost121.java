package com.patron.pclient.fabric;

//#if MC >= 1.21.5
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.patron.pclient.builds.Boxes;
import com.patron.pclient.builds.Eye;
import com.patron.pclient.builds.Ghost;
import com.patron.pclient.mixin.GameRendererAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/**
 * Hayalet yapının 1.21.11'deki çizimi (bkz. 26.3'teki Ghost26): oyunun kendi blok çizicisiyle hazırlanır, katı bloklar ve
 * varlıklardan sonra kendi geçişinde, önce yalnızca derinlik sonra renk olarak çizilir.
 */
public final class Ghost121 extends WorldBlocks {
	public static final Ghost121 INSTANCE = new Ghost121();
	private static final int FULL_LIGHT = 0xF000F0;

	/** solid: katı ve oyuklu bloklar; clear: cam, su, buz. Biri boş olabilir. */
	private record Mesh(GpuBuffer solid, int solidIndices, GpuBuffer clear, int clearIndices) {}

	//#if MC >= 1.21.11
	private static final String SHADER = "core/block";
	//#else
	//$ private static final String SHADER = "core/terrain";
	//#endif
	private static final RenderPipeline DEPTH = pipeline("ghost_depth").withColorWrite(false).withDepthWrite(true).build();
	private static final RenderPipeline COLOR = pipeline("ghost_color").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build();

	/** Dünyadaki yüzeylerle çakışınca titremesin diye kameraya çok az yaklaştırılır. */
	private static RenderPipeline.Builder pipeline(String name) {
		return RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("pclient", "pipeline/" + name))
			.withVertexShader(SHADER).withFragmentShader(SHADER).withShaderDefine("ALPHA_CUTOUT", 0.3f)
			.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER).withUniform("Projection", UniformType.UNIFORM_BUFFER)
			.withUniform("Fog", UniformType.UNIFORM_BUFFER).withSampler("Sampler0").withSampler("Sampler2")
			.withVertexFormat(DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS)
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthBias(-1f, -10f);
	}

	private final ByteBufferBuilder solidBytes = new ByteBufferBuilder(1 << 20), clearBytes = new ByteBufferBuilder(1 << 18);
	/** Sissiz çizim: büyük yapının uzak ucu görüş mesafesi sisinde kaybolmaz (oyunun boş sisiyle aynı değerler). */
	private static GpuBuffer noFog;

	private Ghost121() {}

	/** Kaynaklar yenilenince blok modelleri haritası yeniden oluşur. */
	@Override public Object models() { return Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState()); }

	@Override public Object mesh(Ghost ghost, int x, int y, int z) {
		Minecraft mc = Minecraft.getInstance();
		View view = new View(ghost, mc);
		BlockRenderDispatcher blocks = mc.getBlockRenderer();
		BufferBuilder solid = new BufferBuilder(solidBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
		BufferBuilder clear = new BufferBuilder(clearBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
		PoseStack pose = new PoseStack();
		RandomSource random = RandomSource.create();
		List<BlockModelPart> parts = new ArrayList<>();
		ModelBlockRenderer.enableCaching();
		try {
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			for (int by = y; by < y + 16; by++)
				for (int bz = z; bz < z + 16; bz++)
					for (int bx = x; bx < x + 16; bx++) {
						if (!(ghost.state(bx, by, bz) instanceof BlockState state)) continue;
						at.set(bx, by, bz);
						FluidState fluid = state.getFluidState();
						// Sıvı köşeleri bölüme göre yazılır (0–15).
						if (!fluid.isEmpty())
							blocks.renderLiquid(at, view, new Shifted(ItemBlockRenderTypes.getRenderLayer(fluid) == ChunkSectionLayer.TRANSLUCENT ? clear : solid, x, y, z), state, fluid);
						BlockStateModel model = blocks.getBlockModel(state);
						parts.clear();
						random.setSeed(state.getSeed(at));
						model.collectParts(random, parts);
						if (state.getRenderShape() == RenderShape.MODEL && drawn(parts)) {
							pose.pushPose();
							pose.translate(bx, by, bz);
							blocks.renderBatched(state, at, view, pose, ItemBlockRenderTypes.getChunkRenderType(state) == ChunkSectionLayer.TRANSLUCENT ? clear : solid, true, parts);
							pose.popPose();
						} else if (!(state.getBlock() instanceof LiquidBlock)) box(solid, state, view, at, model.particleIcon());
					}
		} finally {
			ModelBlockRenderer.clearCache();
		}
		try (MeshData s = solid.build(); MeshData c = clear.build()) {
			if (s == null && c == null) return null;
			return new Mesh(upload(s), indices(s), upload(c), indices(c));
		}
	}

	private static boolean drawn(List<BlockModelPart> parts) {
		for (BlockModelPart part : parts) {
			if (!part.getQuads(null).isEmpty()) return true;
			for (Direction d : Direction.values()) if (!part.getQuads(d).isEmpty()) return true;
		}
		return false;
	}

	private static void box(BufferBuilder out, BlockState state, View view, BlockPos at, TextureAtlasSprite sprite) {
		for (AABB b : state.getShape(view, at).toAabbs())
			Boxes.emit(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, at.getX(), at.getY(), at.getZ(), (px, py, pz, u, v, shade) -> {
				int c = (int) (shade * 255);
				out.addVertex(px, py, pz).setColor(c, c, c, 255).setUv(sprite.getU(u), sprite.getV(v)).setLight(FULL_LIGHT).setNormal(0, 1, 0);
			});
	}

	/** Düz renkli kutular; beyaz bir dokunun ortasıyla boyanır. */
	@Override public Object boxes(List<Boxes.Box> boxes) {
		TextureAtlasSprite white = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.SNOW_BLOCK.defaultBlockState()).particleIcon();
		BufferBuilder out = new BufferBuilder(clearBytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
		Boxes.emit(boxes, (x, y, z, r, g, b, a) -> out.addVertex(x, y, z).setColor(r, g, b, a).setUv(white.getU(0.5f), white.getV(0.5f)).setLight(FULL_LIGHT).setNormal(0, 1, 0));
		try (MeshData m = out.build()) {
			return m == null ? null : new Mesh(null, 0, upload(m), indices(m));
		}
	}

	private static GpuBuffer upload(MeshData mesh) {
		return mesh == null ? null : RenderSystem.getDevice().createBuffer(() -> "PClient ghost", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
	}

	private static int indices(MeshData mesh) {
		if (mesh == null) return 0;
		// Ortak dörtgen sırası çizimden önce yeterince büyütülür.
		RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).getBuffer(mesh.drawState().indexCount());
		return mesh.drawState().indexCount();
	}

	@Override public void free(Object mesh) {
		Mesh m = (Mesh) mesh;
		if (m.solid != null) m.solid.close();
		if (m.clear != null) m.clear.close();
	}

	/** Ana geçişte, katı bloklar ve varlıklar çizildikten sonra (açık bir çizim geçişi yokken). */
	public static void draw(Vec3 at, Quaternionf turn) {
		// Birden çok yapı: her biri kendi yerinde, kendi geçişinde çizilir.
		for (Ghost g : Ghost.all()) draw(at, turn, g);
	}

	private static void draw(Vec3 at, Quaternionf turn, Ghost g) {
		Minecraft mc = Minecraft.getInstance();
		g.prepare(at.x, at.y, at.z);
		Vector3f look = new Vector3f(0, 0, -1).rotate(turn), up = new Vector3f(0, 1, 0).rotate(turn);
		float fov = ((GameRendererAccessor) mc.gameRenderer).pclient$fov(mc.gameRenderer.getMainCamera(), 1, true);
		List<Object> meshes = g.visible(new Eye(at.x, at.y, at.z, look.x, look.y, look.z, up.x, up.y, up.z,
			Math.tan(Math.toRadians(fov / 2)), mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight())));
		if (meshes.isEmpty()) return;
		if (noFog == null) try (MemoryStack stack = MemoryStack.stackPush()) {
			var bytes = Std140Builder.onStack(stack, FogRenderer.FOG_UBO_SIZE).putVec4(new Vector4f());
			for (int i = 0; i < 6; i++) bytes.putFloat(Float.MAX_VALUE);
			noFog = RenderSystem.getDevice().createBuffer(() -> "PClient no fog", GpuBuffer.USAGE_UNIFORM, bytes.get());
		}
		var offset = new Vector3f((float) (g.x - at.x), (float) (g.y - at.y), (float) (g.z - at.z));
		//#if MC >= 1.21.11
		var transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), new Vector4f(0.86f, 0.95f, 1f, 0.72f), offset, new Matrix4f());
		//#else
		//$ var transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), new Vector4f(0.86f, 0.95f, 1f, 0.72f), offset, new Matrix4f(), 1f);
		//$ mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).setFilter(false, true);
		//#endif
		var target = mc.getMainRenderTarget();
		var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "PClient ghost", target.getColorTextureView(),
			OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("Fog", noFog);
			pass.setUniform("DynamicTransforms", transform);
			pass.setIndexBuffer(indices.getBuffer(1), indices.type());
			//#if MC >= 1.21.11
			pass.bindTexture("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
			pass.bindTexture("Sampler2", mc.gameRenderer.lightTexture().getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			//#else
			//$ pass.bindSampler("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView());
			//$ pass.bindSampler("Sampler2", mc.gameRenderer.lightTexture().getTextureView());
			//#endif
			for (RenderPipeline p : new RenderPipeline[] { DEPTH, COLOR }) {
				pass.setPipeline(p);
				for (Object o : meshes) if (((Mesh) o).solid != null) draw(pass, ((Mesh) o).solid, ((Mesh) o).solidIndices);
			}
			for (Object o : meshes) if (((Mesh) o).clear != null) draw(pass, ((Mesh) o).clear, ((Mesh) o).clearIndices);
		}
	}

	private static void draw(RenderPass pass, GpuBuffer vertices, int indices) {
		pass.setVertexBuffer(0, vertices);
		pass.drawIndexed(0, 0, indices, 1);
	}

	/** Sıvı çizicisi köşeleri bölüme göre yazar; yapının köşesine göre olsun diye kaydırılır. */
	private record Shifted(BufferBuilder out, int x, int y, int z) implements VertexConsumer {
		@Override public VertexConsumer addVertex(float vx, float vy, float vz) { return out.addVertex(vx + x, vy + y, vz + z); }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
		//#if MC >= 1.21.11
		@Override public VertexConsumer setColor(int color) { return out.setColor(color); }
		//#endif
		@Override public VertexConsumer setUv(float u, float v) { return out.setUv(u, v); }
		@Override public VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
		@Override public VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
		@Override public VertexConsumer setNormal(float nx, float ny, float nz) { return out.setNormal(nx, ny, nz); }
		//#if MC >= 1.21.11
		@Override public VertexConsumer setLineWidth(float w) { return out.setLineWidth(w); }
		//#endif
	}

	/** Yapıyı oyunun blok çizicisine dünya gibi gösterir: yerler yapının köşesine göre, ışık her yerde tam. */
	private record View(Ghost ghost, Minecraft mc) implements BlockAndTintGetter {
		@Override public BlockState getBlockState(BlockPos p) {
			return ghost.state(p.getX(), p.getY(), p.getZ()) instanceof BlockState s ? s : Blocks.AIR.defaultBlockState();
		}

		@Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
		@Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
		@Override public float getShade(Direction d, boolean shaded) { return !shaded ? 1 : d == Direction.DOWN ? 0.5f : d == Direction.UP ? 1 : d.getAxis() == Direction.Axis.Z ? 0.8f : 0.6f; }
		@Override public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
		@Override public int getBrightness(LightLayer layer, BlockPos p) { return 15; }
		@Override public int getRawBrightness(BlockPos p, int dark) { return 15; }
		@Override public int getBlockTint(BlockPos p, ColorResolver color) { return mc.level == null ? -1 : mc.level.getBlockTint(p.offset(ghost.x, ghost.y, ghost.z), color); }
		@Override public int getHeight() { return 512; }
		@Override public int getMinY() { return 0; }
	}
}
//#else
//$ /** 1.21.5 öncesinde hayaleti GhostGl çizer. */
//$ public final class Ghost121 { private Ghost121() {} }
//#endif
