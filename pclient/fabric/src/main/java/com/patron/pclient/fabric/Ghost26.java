package com.patron.pclient.fabric;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
//#if MC >= 26.3
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
//#else
//$ import com.mojang.blaze3d.buffers.GpuBuffer;
//$ import com.mojang.blaze3d.pipeline.BlendFunction;
//$ import com.mojang.blaze3d.pipeline.ColorTargetState;
//$ import com.mojang.blaze3d.pipeline.DepthStencilState;
//$ import com.mojang.blaze3d.pipeline.RenderPipeline;
//$ import com.mojang.blaze3d.platform.CompareOp;
//$ import com.mojang.blaze3d.systems.RenderPass;
//$ import com.mojang.blaze3d.textures.FilterMode;
//#endif
//#if MC < 26.2
//$ import com.mojang.blaze3d.vertex.VertexFormat;
//#elif MC < 26.3
//$ import com.mojang.blaze3d.GpuFormat;
//$ import com.mojang.blaze3d.PrimitiveTopology;
//#endif
import com.patron.pclient.builds.Boxes;
import com.patron.pclient.builds.Eye;
import com.patron.pclient.builds.Ghost;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
//#if MC >= 26.2
import net.minecraft.client.renderer.BindGroupLayouts;
//#endif
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

/**
 * Hayalet yapının 26.x'teki çizimi. Bölümler oyunun kendi blok çizicisiyle hazırlanır; katı bloklardan hemen sonra, önce
 * yalnızca derinlik sonra renk olarak çizilir: yapının iç duvarları dışından görünmez.
 */
public final class Ghost26 extends WorldBlocks {
	public static final Ghost26 INSTANCE = new Ghost26();
	private static final int FULL_LIGHT = 0xF000F0;

	/** solid: katı ve oyuklu bloklar; clear: cam, su, buz. Biri boş olabilir. */
	private record Mesh(GpuBuffer solid, int solidIndices, GpuBuffer clear, int clearIndices) {}

	//#if MC >= 26.2
	private static final PrimitiveTopology QUADS = PrimitiveTopology.QUADS;
	private static final RenderPipeline DEPTH = pipeline("ghost_depth", new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_NONE), true);
	//#else
	//$ private static final VertexFormat.Mode QUADS = VertexFormat.Mode.QUADS;
	//$ private static final RenderPipeline DEPTH = pipeline("ghost_depth", new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE), true);
	//#endif
	private static final RenderPipeline COLOR = pipeline("ghost_color", new ColorTargetState(BlendFunction.TRANSLUCENT), false);

	/** Dünyadaki yüzeylerle çakışınca titremesin diye kameraya çok az yaklaştırılır (26.2'den beri derinlik terstir: artı yakın). */
	private static RenderPipeline pipeline(String name, ColorTargetState color, boolean depth) {
		return RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("pclient", "pipeline/" + name))
			.withVertexShader("core/block").withFragmentShader("core/block").withShaderDefine("ALPHA_CUTOUT", 0.3f)
			//#if MC >= 26.2
			.withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.FOG).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER2).withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withVertexBinding(0, DefaultVertexFormat.BLOCK).withPrimitiveTopology(PrimitiveTopology.QUADS).withColorTargetState(color)
			.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depth, 1f, 10f)).build();
			//#else
			//$ .withUniform("DynamicTransforms", com.mojang.blaze3d.shaders.UniformType.UNIFORM_BUFFER).withUniform("Projection", com.mojang.blaze3d.shaders.UniformType.UNIFORM_BUFFER)
			//$ .withUniform("Fog", com.mojang.blaze3d.shaders.UniformType.UNIFORM_BUFFER).withUniform("Globals", com.mojang.blaze3d.shaders.UniformType.UNIFORM_BUFFER).withSampler("Sampler0").withSampler("Sampler2")
			//$ .withVertexFormat(DefaultVertexFormat.BLOCK, QUADS).withColorTargetState(color)
			//$ .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, depth, -1f, -10f)).build();
			//#endif
	}

	private final ByteBufferBuilder solidBytes = new ByteBufferBuilder(1 << 20), clearBytes = new ByteBufferBuilder(1 << 18);

	private Ghost26() {}

	@Override public Object models() { return Minecraft.getInstance().getModelManager().getBlockStateModelSet(); }

	@Override public Object mesh(Ghost ghost, int x, int y, int z) {
		Minecraft mc = Minecraft.getInstance();
		View view = new View(ghost, mc);
		var models = mc.getModelManager().getBlockStateModelSet();
		BufferBuilder solid = new BufferBuilder(solidBytes, QUADS, DefaultVertexFormat.BLOCK);
		BufferBuilder clear = new BufferBuilder(clearBytes, QUADS, DefaultVertexFormat.BLOCK);
		ModelBlockRenderer blocks = new ModelBlockRenderer(true, true, mc.getBlockColors());
		FluidRenderer fluids = new FluidRenderer(mc.getModelManager().getFluidStateModelSet());
		List<BlockStateModelPart> parts = new ArrayList<>();
		BlockModelLighter.enableCaching();
		try {
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			for (int by = y; by < y + 16; by++)
				for (int bz = z; bz < z + 16; bz++)
					for (int bx = x; bx < x + 16; bx++) {
						if (!(ghost.state(bx, by, bz) instanceof BlockState state)) continue;
						at.set(bx, by, bz);
						FluidState fluid = state.getFluidState();
						// Sıvı köşeleri bölüme göre yazılır (0–15).
						if (!fluid.isEmpty()) fluids.tesselate(view, at, layer -> new Shifted(layer == ChunkSectionLayer.TRANSLUCENT ? clear : solid, x, y, z), state, fluid);
						BlockStateModel model = models.get(state);
						if (state.getRenderShape() == RenderShape.MODEL && drawn(model, state, parts))
							blocks.tesselateBlock((qx, qy, qz, quad, instance) -> (quad.materialInfo().layer() == ChunkSectionLayer.TRANSLUCENT ? clear : solid)
								.putBlockBakedQuad(qx, qy, qz, quad, instance), bx, by, bz, view, at, state, model, state.getSeed(at));
						else if (fluid.isEmpty() || !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) box(solid, state, view, at, model.particleMaterial().sprite());
					}
		} finally {
			BlockModelLighter.clearCache();
		}
		try (MeshData s = solid.build(); MeshData c = clear.build()) {
			if (s == null && c == null) return null;
			return new Mesh(upload(s), indices(s), upload(c), indices(c));
		}
	}

	private static boolean drawn(BlockStateModel model, BlockState state, List<BlockStateModelPart> parts) {
		parts.clear();
		model.collectParts(RandomSource.create(42), parts);
		for (BlockStateModelPart part : parts) {
			if (!part.getQuads(null).isEmpty()) return true;
			for (Direction d : Direction.values()) if (!part.getQuads(d).isEmpty()) return true;
		}
		return false;
	}

	private static void box(BufferBuilder out, BlockState state, View view, BlockPos at, TextureAtlasSprite sprite) {
		for (AABB b : state.getShape(view, at).toAabbs())
			Boxes.emit(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, at.getX(), at.getY(), at.getZ(), (px, py, pz, u, v, shade) -> {
				int c = (int) (shade * 255);
				out.addVertex(px, py, pz).setColor(c, c, c, 255).setUv(sprite.getU(u), sprite.getV(v)).setLight(FULL_LIGHT);
			});
	}

	/** Düz renkli kutular; beyaz bir dokunun ortasıyla boyanır. */
	@Override public Object boxes(List<Boxes.Box> boxes) {
		TextureAtlasSprite white = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(Blocks.SNOW_BLOCK.defaultBlockState()).particleMaterial().sprite();
		BufferBuilder out = new BufferBuilder(clearBytes, QUADS, DefaultVertexFormat.BLOCK);
		Boxes.emit(boxes, (x, y, z, r, g, b, a) -> out.addVertex(x, y, z).setColor(r, g, b, a).setUv(white.getU(0.5f), white.getV(0.5f)).setLight(FULL_LIGHT));
		try (MeshData m = out.build()) {
			return m == null ? null : new Mesh(null, 0, upload(m), indices(m));
		}
	}

	private static GpuBuffer upload(MeshData mesh) {
		return mesh == null ? null : RenderSystem.getDevice().createBuffer(() -> "PClient ghost", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
	}

	private static int indices(MeshData mesh) {
		if (mesh == null) return 0;
		// Ortak dörtgen sırası çizimden önce yeterince büyütülür: çizim geçişinin içinde tampon oluşturulmaz.
		RenderSystem.getSequentialBuffer(QUADS).getBuffer(mesh.drawState().indexCount());
		return mesh.drawState().indexCount();
	}

	@Override public void free(Object mesh) {
		Mesh m = (Mesh) mesh;
		if (m.solid != null) m.solid.close();
		if (m.clear != null) m.clear.close();
	}

	/** Sissiz çizim: büyük yapının uzak ucu görüş mesafesi sisinde kaybolmaz (oyunun boş sisiyle aynı değerler). */
	private static GpuBuffer noFog;

	/** Kare başında, çizim geçişlerinin dışında. */
	public static void prepare(CameraRenderState camera) {
		if (Ghost.all().isEmpty()) return;
		if (noFog == null) try (MemoryStack stack = MemoryStack.stackPush()) {
			var bytes = Std140Builder.onStack(stack, FogRenderer.FOG_UBO_SIZE).putVec4(new Vector4f());
			for (int i = 0; i < 6; i++) bytes.putFloat(Float.MAX_VALUE);
			noFog = RenderSystem.getDevice().createBuffer(() -> "PClient no fog", GpuBuffer.USAGE_UNIFORM, bytes.get());
		}
		for (Ghost g : Ghost.all()) g.prepare(camera.pos.x, camera.pos.y, camera.pos.z);
	}

	//#if MC < 26.3
	//$ /** 26.3 öncesinde katı bloklar kendi geçişlerinde çizilir: hayalet için ayrı bir geçiş açılır. */
	//$ public static void draw(CameraRenderState camera) {
	//$ 	if (Ghost.all().isEmpty()) return;
	//$ 	prepare(camera);
	//#if MC >= 26.2
	//$ 	var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
	//$ 	Optional<org.joml.Vector4fc> keep = Optional.empty();
	//#else
	//$ 	var target = Minecraft.getInstance().getMainRenderTarget();
	//$ 	var keep = java.util.OptionalInt.empty();
	//#endif
	//$ 	// Tampona yazmak açık geçişte olmaz: her yapının dönüşümü geçişten önce hazırlanır.
	//$ 	List<com.mojang.blaze3d.buffers.GpuBufferSlice> places = new ArrayList<>();
	//$ 	for (Ghost g : Ghost.all()) places.add(place(camera, g));
	//$ 	try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "PClient ghost", target.getColorTextureView(), keep, target.getDepthTextureView(), java.util.OptionalDouble.empty())) {
	//$ 		Eye eye = eye(camera);
	//$ 		int i = 0;
	//$ 		for (Ghost g : Ghost.all()) draw(pass, places.get(i++), g.visible(eye));
	//$ 	}
	//$ }
	//#endif

	private static Eye eye(CameraRenderState camera) {
		Vector3f look = new Vector3f(0, 0, -1).rotate(camera.orientation), up = new Vector3f(0, 1, 0).rotate(camera.orientation);
		return new Eye(camera.pos.x, camera.pos.y, camera.pos.z, look.x, look.y, look.z, up.x, up.y, up.z,
			1 / camera.projectionMatrix.m11(), camera.projectionMatrix.m11() / camera.projectionMatrix.m00());
	}

	/** Açık olan ana geçişte, katı bloklardan hemen sonra. */
	public static void draw(RenderPass pass, CameraRenderState camera) {
		if (Ghost.all().isEmpty()) return;
		Eye eye = eye(camera);
		// Birden çok yapı: her biri kendi yerinde çizilir.
		for (Ghost g : Ghost.all()) draw(pass, place(camera, g), g.visible(eye));
	}

	//#if MC >= 26.3
	private static com.mojang.renderpearl.api.buffers.GpuBufferSlice place(CameraRenderState camera, Ghost g) {
	//#else
	//$ private static com.mojang.blaze3d.buffers.GpuBufferSlice place(CameraRenderState camera, Ghost g) {
	//#endif
		var offset = new Vector3f((float) (g.x - camera.pos.x), (float) (g.y - camera.pos.y), (float) (g.z - camera.pos.z));
		//#if MC >= 26.2
		var view = RenderSystem.getModelViewMatrixCopy();
		//#else
		//$ var view = RenderSystem.getModelViewMatrix();
		//#endif
		return RenderSystem.getDynamicUniforms().writeTransform(view, new Vector4f(0.86f, 0.95f, 1f, 0.72f), offset, new Matrix4f());
	}

	//#if MC >= 26.3
	private static void draw(RenderPass pass, com.mojang.renderpearl.api.buffers.GpuBufferSlice transform, List<Object> meshes) {
	//#else
	//$ private static void draw(RenderPass pass, com.mojang.blaze3d.buffers.GpuBufferSlice transform, List<Object> meshes) {
	//#endif
		if (meshes.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("Fog", noFog.slice());
		var indices = RenderSystem.getSequentialBuffer(QUADS);
		//#if MC >= 26.3
		pass.setIndexBuffer(indices.getBuffer(), indices.type());
		//#else
		//$ pass.setIndexBuffer(indices.getBuffer(1), indices.type());
		//#endif
		pass.setUniform("DynamicTransforms", transform);
		//#if MC >= 26.3
		pass.setUniform("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
		pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		//#else
		//$ pass.bindTexture("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
		//$ pass.bindTexture("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		//#endif
		for (RenderPipeline p : new RenderPipeline[] { DEPTH, COLOR }) {
			//#if MC >= 26.3
			pass.setPipeline(RenderSystem.getCompiledPipeline(p));
			//#else
			//$ pass.setPipeline(p);
			//#endif
			for (Object o : meshes) if (((Mesh) o).solid != null) draw(pass, ((Mesh) o).solid, ((Mesh) o).solidIndices);
		}
		for (Object o : meshes) if (((Mesh) o).clear != null) draw(pass, ((Mesh) o).clear, ((Mesh) o).clearIndices);
	}

	private static void draw(RenderPass pass, GpuBuffer vertices, int indices) {
		//#if MC >= 26.2
		pass.setVertexBuffer(0, vertices.slice());
		//#else
		//$ pass.setVertexBuffer(0, vertices);
		//#endif
		//#if MC >= 26.2
		pass.drawIndexed(indices, 1, 0, 0, 0);
		//#else
		//$ pass.drawIndexed(0, 0, indices, 1);
		//#endif
	}

	/** Sıvı çizicisi köşeleri bölüme göre yazar; yapının köşesine göre olsun diye kaydırılır. */
	private static final class Shifted implements com.mojang.blaze3d.vertex.VertexConsumer {
		private final BufferBuilder out;
		private final int x, y, z;

		Shifted(BufferBuilder out, int x, int y, int z) {
			this.out = out;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		@Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float vx, float vy, float vz) { return out.addVertex(vx + x, vy + y, vz + z); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int color) { return out.setColor(color); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return out.setUv(u, v); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
		//#if MC >= 26.3
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setUv3(float u, float v) { return out.setUv3(u, v); }
		//#endif
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float nx, float ny, float nz) { return out.setNormal(nx, ny, nz); }
		@Override public com.mojang.blaze3d.vertex.VertexConsumer setLineWidth(float w) { return out.setLineWidth(w); }
	}

	/** Yapıyı oyunun blok çizicisine dünya gibi gösterir: yerler yapının köşesine göre, ışık her yerde tam. */
	private record View(Ghost ghost, Minecraft mc) implements BlockAndTintGetter {
		@Override public BlockState getBlockState(BlockPos p) {
			return ghost.state(p.getX(), p.getY(), p.getZ()) instanceof BlockState s ? s : Blocks.AIR.defaultBlockState();
		}

		@Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
		@Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
		@Override public CardinalLighting cardinalLighting() { return CardinalLighting.DEFAULT; }
		@Override public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
		@Override public int getBrightness(LightLayer layer, BlockPos p) { return 15; }
		@Override public int getRawBrightness(BlockPos p, int dark) { return 15; }
		@Override public int getBlockTint(BlockPos p, ColorResolver color) { return mc.level == null ? -1 : mc.level.getBlockTint(p.offset(ghost.x, ghost.y, ghost.z), color); }
		@Override public int getHeight() { return 512; }
		@Override public int getMinY() { return 0; }
	}
}
