package com.patron.pclient.fabric;

import com.mojang.blaze3d.vertex.BufferBuilder;
//#if MC >= 1.21
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
//#endif
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
//#if MC >= 1.15
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
//#endif
//#if MC >= 1.17
import com.mojang.blaze3d.vertex.VertexFormat;
//#endif
import com.patron.pclient.builds.Boxes;
import com.patron.pclient.builds.Eye;
import com.patron.pclient.builds.Ghost;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * Hayalet yapının 1.14.4 – 1.21.4'teki çizimi (bkz. 1.21.11'deki Ghost121). Bölümler oyunun kendi blok çizicisiyle hazırlanır;
 * oyunun çizim düzeni bu sürümler arasında çok değiştiği için ekrana kendi küçük gölgelendiricisi ve tamponlarıyla, doğrudan
 * OpenGL ile basılır. Değiştirdiği her OpenGL durumu çizimden sonra eski haline döner.
 */
public final class GhostGl extends WorldBlocks {
	public static final GhostGl INSTANCE = new GhostGl();
	private static final int FULL_LIGHT = 0xF000F0;

	/** Ekran kartındaki köşeler: konum 0, renk 12, doku yeri 16. bayttan başlar (blok köşe biçimi). */
	private record Part(int buffer, int stride, int vertices) {}

	/** solid: katı ve oyuklu bloklar; clear: cam, su, buz. Biri boş olabilir. */
	private record Mesh(Part solid, Part clear) {}

	//#if MC >= 1.21
	private final ByteBufferBuilder solidBytes = new ByteBufferBuilder(1 << 20), clearBytes = new ByteBufferBuilder(1 << 18);
	//#else
	//$ private final BufferBuilder solidBytes = new BufferBuilder(1 << 18), clearBytes = new BufferBuilder(1 << 16);
	//#endif

	private GhostGl() {}

	/** Kaynaklar yenilenince blok modelleri yeniden oluşur. */
	@Override public Object models() { return Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState()); }

	// --- Hazırlık ---

	//#if MC >= 1.21
	private static BufferBuilder begin(ByteBufferBuilder bytes) { return new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK); }
	//#else
	//$ private static BufferBuilder begin(BufferBuilder out) {
		//#if MC >= 1.17
	//$ 	out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
		//#else
	//$ 	out.begin(GL11.GL_QUADS, DefaultVertexFormat.BLOCK);
		//#endif
	//$ 	return out;
	//$ }
	//#endif

	/** Yazılan köşeleri ekran kartına yükler; hiç köşe yoksa null. */
	private static Part end(BufferBuilder out) {
		//#if MC >= 1.21
		try (var mesh = out.build()) {
			return mesh == null ? null : upload(mesh.vertexBuffer(), mesh.drawState().vertexCount());
		}
		//#elif MC >= 1.19
		//$ var mesh = out.endOrDiscardIfEmpty();
		//$ if (mesh == null) return null;
		//$ try {
		//$ 	return upload(mesh.vertexBuffer(), mesh.drawState().vertexCount());
		//$ } finally {
		//$ 	mesh.release();
		//$ }
		//#elif MC >= 1.15
		//$ out.end();
		//$ var mesh = out.popNextBuffer();
		//$ return upload(mesh.getSecond(), mesh.getFirst().vertexCount());
		//#else
		//$ out.end();
		//$ Part p = upload(out.getBuffer(), out.getVertexCount());
		//$ out.clear();
		//$ return p;
		//#endif
	}

	private static Part upload(ByteBuffer bytes, int vertices) {
		if (vertices == 0) return null;
		int before = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING), id = GL15.glGenBuffers();
		// Başka modlar köşe biçimini genişletebilir: bir köşenin boyu verinin kendisinden bulunur.
		int stride = bytes.remaining() / vertices;
		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, id);
		GL15.glBufferData(GL15.GL_ARRAY_BUFFER, bytes, GL15.GL_STATIC_DRAW);
		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, before);
		return new Part(id, stride, vertices);
	}

	@Override public Object mesh(Ghost ghost, int x, int y, int z) {
		Minecraft mc = Minecraft.getInstance();
		View view = new View(ghost, mc);
		BlockRenderDispatcher blocks = mc.getBlockRenderer();
		BufferBuilder solid = begin(solidBytes), clear = begin(clearBytes);
		//#if MC >= 1.15
		PoseStack pose = new PoseStack();
		//#endif
		//#if MC >= 1.19
		var random = net.minecraft.util.RandomSource.create();
		//#else
		//$ var random = new java.util.Random();
		//#endif
		ModelBlockRenderer.enableCaching();
		try {
			BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
			for (int by = y; by < y + 16; by++)
				for (int bz = z; bz < z + 16; bz++)
					for (int bx = x; bx < x + 16; bx++) {
						if (!(ghost.state(bx, by, bz) instanceof BlockState state)) continue;
						at.set(bx, by, bz);
						FluidState fluid = state.getFluidState();
						if (!fluid.isEmpty()) {
							//#if MC >= 1.15
							// Sıvı köşeleri bölüme göre yazılır (0–15).
							VertexConsumer to = new Shifted(ItemBlockRenderTypes.getRenderLayer(fluid) == RenderType.translucent() ? clear : solid, x, y, z);
							//#if MC >= 1.18
							blocks.renderLiquid(at, view, to, state, fluid);
							//#else
							//$ blocks.renderLiquid(at, view, to, fluid);
							//#endif
							//#else
							//$ blocks.renderLiquid(at, view, fluid.getRenderLayer() == net.minecraft.world.level.BlockLayer.TRANSLUCENT ? clear : solid, fluid);
							//#endif
						}
						BakedModel model = blocks.getBlockModel(state);
						boolean drawn = false;
						if (state.getRenderShape() == RenderShape.MODEL) {
							random.setSeed(42);
							drawn = !model.getQuads(state, null, random).isEmpty();
							for (Direction d : Direction.values()) if (!drawn) drawn = !model.getQuads(state, d, random).isEmpty();
						}
						if (drawn) {
							//#if MC >= 1.15
							pose.pushPose();
							pose.translate(bx, by, bz);
							blocks.renderBatched(state, at, view, pose, ItemBlockRenderTypes.getChunkRenderType(state) == RenderType.translucent() ? clear : solid, true, random);
							pose.popPose();
							//#else
							//$ blocks.renderBatched(state, at, view, state.getBlock().getRenderLayer() == net.minecraft.world.level.BlockLayer.TRANSLUCENT ? clear : solid, random);
							//#endif
						} else if (!(state.getBlock() instanceof LiquidBlock)) box(solid, state, view, at, model.getParticleIcon());
					}
		} finally {
			ModelBlockRenderer.clearCache();
		}
		Part s = end(solid), c = end(clear);
		return s == null && c == null ? null : new Mesh(s, c);
	}

	private static void put(BufferBuilder out, float x, float y, float z, int r, int g, int b, int a, float u, float v) {
		//#if MC >= 1.21
		out.addVertex(x, y, z).setColor(r, g, b, a).setUv(u, v).setLight(FULL_LIGHT).setNormal(0, 1, 0);
		//#elif MC >= 1.15
		//$ out.vertex(x, y, z).color(r, g, b, a).uv(u, v).uv2(FULL_LIGHT).normal(0, 1, 0).endVertex();
		//#else
		//$ out.vertex(x, y, z).color(r, g, b, a).uv(u, v).uv2(240, 240).endVertex();
		//#endif
	}

	/** Modeli olmayan blok (sandık, tabela, kafa…): biçimi kadar kutu. */
	private static void box(BufferBuilder out, BlockState state, View view, BlockPos at, TextureAtlasSprite sprite) {
		float u0 = sprite.getU0(), v0 = sprite.getV0(), du = sprite.getU1() - u0, dv = sprite.getV1() - v0;
		for (AABB b : state.getShape(view, at).toAabbs())
			Boxes.emit(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, at.getX(), at.getY(), at.getZ(), (px, py, pz, u, v, shade) -> {
				int c = (int) (shade * 255);
				put(out, px, py, pz, c, c, c, 255, u0 + du * u, v0 + dv * v);
			});
	}

	/** Düz renkli kutular; kar dokusunun ortasıyla boyanır. */
	@Override public Object boxes(List<Boxes.Box> boxes) {
		TextureAtlasSprite white = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.SNOW_BLOCK.defaultBlockState()).getParticleIcon();
		float u = (white.getU0() + white.getU1()) / 2, v = (white.getV0() + white.getV1()) / 2;
		BufferBuilder out = begin(clearBytes);
		Boxes.emit(boxes, (x, y, z, r, g, b, a) -> put(out, x, y, z, r, g, b, a, u, v));
		Part p = end(out);
		return p == null ? null : new Mesh(null, p);
	}

	@Override public void free(Object mesh) {
		Mesh m = (Mesh) mesh;
		if (m.solid != null) GL15.glDeleteBuffers(m.solid.buffer);
		if (m.clear != null) GL15.glDeleteBuffers(m.clear.buffer);
	}

	// --- Çizim ---

	private static int program, vertexArray, indexBuffer, indexed, uMatrix, uTint, uCut;

	/**
	 * Katı bloklar ve varlıklardan sonra, yarı saydam araziden önce. view: kameranın dönüşü (ve sallanması), projection: izdüşüm;
	 * ikisi de sütun sırasıyla 16 sayı. camX/Y/Z: dünyanın çizildiği başlangıç noktası.
	 */
	public static void draw(double camX, double camY, double camZ, float[] view, float[] projection) {
		if (Ghost.all().isEmpty()) return;
		float[] m = view, p = projection;
		// Gözün yeri dönüşümün kendisinden okunur: üçüncü şahıs ve sallanma da içindedir.
		double x = camX - (m[0] * m[12] + m[1] * m[13] + m[2] * m[14]), y = camY - (m[4] * m[12] + m[5] * m[13] + m[6] * m[14]), z = camZ - (m[8] * m[12] + m[9] * m[13] + m[10] * m[14]);
		Eye eye = new Eye(x, y, z, -m[2], -m[6], -m[10], m[1], m[5], m[9], 1 / p[5], p[5] / p[0]);
		for (Ghost g : Ghost.all()) g.prepare(x, y, z);
		State before = new State();
		try {
			before.save();
			//#if MC >= 1.16
			// "Muhteşem" grafik: yarı saydam arazi ayrı bir hedefe çizilir, hayalet ana hedefe.
			if (Minecraft.useShaderTransparency()) GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
			//#endif
			setup();
			// Birden çok yapı: her biri kendi yerinde çizilir.
			for (Ghost g : Ghost.all()) draw(g, g.visible(eye), camX, camY, camZ, multiply(p, m));
		} finally {
			before.restore();
		}
	}

	private static void setup() {
		if (program == 0) {
			program = program();
			uMatrix = GL20.glGetUniformLocation(program, "Matrix");
			uTint = GL20.glGetUniformLocation(program, "Tint");
			uCut = GL20.glGetUniformLocation(program, "Cut");
			vertexArray = GL30.glGenVertexArrays();
			indexBuffer = GL15.glGenBuffers();
		}
		GL20.glUseProgram(program);
		GL20.glUniform1i(GL20.glGetUniformLocation(program, "Atlas"), 0);
		GL20.glUniform4f(uTint, 0.86f, 0.95f, 1f, 0.72f);
		GL30.glBindVertexArray(vertexArray);
		GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
		for (int i = 0; i < 3; i++) GL20.glEnableVertexAttribArray(i);
		GL13.glActiveTexture(GL13.GL_TEXTURE0);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas());
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthFunc(GL11.GL_LEQUAL);
		GL11.glEnable(GL11.GL_CULL_FACE);
		// Dünyadaki yüzeylerle çakışınca titremesin diye kameraya çok az yaklaştırılır.
		GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
		GL11.glPolygonOffset(-1f, -10f);
		//#if MC < 1.17
		//$ GL11.glDisable(GL11.GL_ALPHA_TEST);
		//#endif
	}

	private static int atlas() { return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId(); }

	private static void draw(Ghost g, List<Object> meshes, double camX, double camY, double camZ, float[] matrix) {
		if (meshes.isEmpty()) return;
		int most = 0;
		for (Object o : meshes) {
			Mesh m = (Mesh) o;
			most = Math.max(most, Math.max(m.solid == null ? 0 : m.solid.vertices, m.clear == null ? 0 : m.clear.vertices));
		}
		index(most / 4);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			GL20.glUniformMatrix4fv(uMatrix, false, stack.floats(translate(matrix, (float) (g.x - camX), (float) (g.y - camY), (float) (g.z - camZ))));
		}
		// Önce yalnızca derinlik, sonra renk: yapının iç duvarları dışından görünmez.
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glColorMask(false, false, false, false);
		GL11.glDepthMask(true);
		GL20.glUniform1f(uCut, 0.3f);
		for (Object o : meshes) draw(((Mesh) o).solid);
		GL11.glColorMask(true, true, true, true);
		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_BLEND);
		GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
		for (Object o : meshes) draw(((Mesh) o).solid);
		GL20.glUniform1f(uCut, 0.01f);
		for (Object o : meshes) draw(((Mesh) o).clear);
	}

	private static void draw(Part p) {
		if (p == null) return;
		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, p.buffer);
		GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, p.stride, 0);
		GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, p.stride, 12);
		GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, p.stride, 16);
		GL11.glDrawElements(GL11.GL_TRIANGLES, p.vertices / 4 * 6, GL11.GL_UNSIGNED_INT, 0);
	}

	/** Dörtgenleri ikişer üçgene bölen ortak sıra; gerektikçe büyür. */
	private static void index(int quads) {
		if (quads <= indexed) return;
		indexed = Math.max(quads, Math.max(4096, indexed * 2));
		IntBuffer b = MemoryUtil.memAllocInt(indexed * 6);
		try {
			for (int i = 0; i < indexed; i++) b.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4 + 2).put(i * 4 + 3).put(i * 4);
			b.flip();
			GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, b, GL15.GL_STATIC_DRAW);
		} finally {
			MemoryUtil.memFree(b);
		}
	}

	private static int program() {
		//#if MC >= 1.17
		String in = "#version 150\n#define IN in\n#define OUT out\n", frag = "#version 150\n#define IN in\n#define SAMPLE texture\nout vec4 Color;\n";
		//#else
		//$ String in = "#version 120\n#define IN attribute\n#define OUT varying\n", frag = "#version 120\n#define IN varying\n#define SAMPLE texture2D\n#define Color gl_FragColor\n";
		//#endif
		int v = shader(GL20.GL_VERTEX_SHADER, in + "IN vec3 Position;\nIN vec4 Tone;\nIN vec2 Place;\nuniform mat4 Matrix;\nOUT vec4 tone;\nOUT vec2 place;\n"
			+ "void main() { gl_Position = Matrix * vec4(Position, 1.0); tone = Tone; place = Place; }\n");
		int f = shader(GL20.GL_FRAGMENT_SHADER, frag + "IN vec4 tone;\nIN vec2 place;\nuniform sampler2D Atlas;\nuniform vec4 Tint;\nuniform float Cut;\n"
			+ "void main() { vec4 c = SAMPLE(Atlas, place) * tone; if (c.a < Cut) discard; Color = c * Tint; }\n");
		int id = GL20.glCreateProgram();
		GL20.glAttachShader(id, v);
		GL20.glAttachShader(id, f);
		GL20.glBindAttribLocation(id, 0, "Position");
		GL20.glBindAttribLocation(id, 1, "Tone");
		GL20.glBindAttribLocation(id, 2, "Place");
		GL20.glLinkProgram(id);
		GL20.glDeleteShader(v);
		GL20.glDeleteShader(f);
		if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("hayalet gölgelendiricisi: " + GL20.glGetProgramInfoLog(id));
		return id;
	}

	private static int shader(int type, String source) {
		int id = GL20.glCreateShader(type);
		GL20.glShaderSource(id, source);
		GL20.glCompileShader(id);
		if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("hayalet gölgelendiricisi: " + GL20.glGetShaderInfoLog(id));
		return id;
	}

	/** Sabit işlevli OpenGL'in matrisi (1.17 öncesi). */
	public static float[] matrix(int which) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			FloatBuffer b = stack.mallocFloat(16);
			GL11.glGetFloatv(which, b);
			float[] out = new float[16];
			b.get(out);
			return out;
		}
	}

	//#if MC >= 1.19.3
	public static float[] array(org.joml.Matrix4f m) { return m.get(new float[16]); }
	//#elif MC >= 1.15
	//$ public static float[] array(com.mojang.math.Matrix4f m) {
	//$ 	try (MemoryStack stack = MemoryStack.stackPush()) {
	//$ 		FloatBuffer b = stack.mallocFloat(16);
	//$ 		m.store(b);
	//$ 		float[] out = new float[16];
	//$ 		for (int i = 0; i < 16; i++) out[i] = b.get(i);
	//$ 		return out;
	//$ 	}
	//$ }
	//#endif

	private static float[] multiply(float[] a, float[] b) {
		float[] out = new float[16];
		for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) for (int k = 0; k < 4; k++) out[c * 4 + r] += a[k * 4 + r] * b[c * 4 + k];
		return out;
	}

	private static float[] translate(float[] m, float x, float y, float z) {
		float[] out = m.clone();
		for (int r = 0; r < 4; r++) out[12 + r] = m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r];
		return out;
	}

	/** Çizimin değiştirdiği OpenGL durumu; oyunun hatırladığıyla gerçek durum ayrışmasın diye aynen geri konur. */
	private static final class State {
		private static final int[] SWITCHES = { GL11.GL_BLEND, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_POLYGON_OFFSET_FILL,
			//#if MC < 1.17
			//$ GL11.GL_ALPHA_TEST,
			//#endif
		};
		private final boolean[] on = new boolean[SWITCHES.length], color = new boolean[4];
		private int frame, readFrame, program, array, buffer, unit, texture, srcRgb, dstRgb, srcAlpha, dstAlpha, depth, min, mag;
		private boolean depthMask;
		private float factor, units;

		void save() {
			for (int i = 0; i < on.length; i++) on[i] = GL11.glIsEnabled(SWITCHES[i]);
			frame = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
			readFrame = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
			program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
			array = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
			buffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
			unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
			dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
			srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
			dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
			depth = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
			depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
			factor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
			units = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);
			try (MemoryStack stack = MemoryStack.stackPush()) {
				ByteBuffer b = stack.malloc(4);
				GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, b);
				for (int i = 0; i < 4; i++) color[i] = b.get(i) != 0;
			}
			// Uzaktaki dokular titremesin: blok dokuları küçültülmüş kopyalarıyla okunur (dokunun kendi ayarı da geri konur).
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas());
			min = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
			mag = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_LINEAR);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		}

		void restore() {
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFrame);
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas());
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, min);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, mag);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
			GL13.glActiveTexture(unit);
			for (int i = 0; i < on.length; i++) if (on[i]) GL11.glEnable(SWITCHES[i]); else GL11.glDisable(SWITCHES[i]);
			GL14.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
			GL11.glDepthFunc(depth);
			GL11.glDepthMask(depthMask);
			GL11.glPolygonOffset(factor, units);
			GL11.glColorMask(color[0], color[1], color[2], color[3]);
			GL30.glBindVertexArray(array);
			GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
			GL20.glUseProgram(program);
		}
	}

	//#if MC >= 1.15
	/** Sıvı çizicisi köşeleri bölüme göre yazar; yapının köşesine göre olsun diye kaydırılır. */
	private record Shifted(BufferBuilder out, int x, int y, int z) implements VertexConsumer {
		//#if MC >= 1.21
		@Override public VertexConsumer addVertex(float vx, float vy, float vz) { return out.addVertex(vx + x, vy + y, vz + z); }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { return out.setColor(r, g, b, a); }
		@Override public VertexConsumer setUv(float u, float v) { return out.setUv(u, v); }
		@Override public VertexConsumer setUv1(int u, int v) { return out.setUv1(u, v); }
		@Override public VertexConsumer setUv2(int u, int v) { return out.setUv2(u, v); }
		@Override public VertexConsumer setNormal(float nx, float ny, float nz) { return out.setNormal(nx, ny, nz); }
		//#else
		//$ @Override public VertexConsumer vertex(double vx, double vy, double vz) { return out.vertex(vx + x, vy + y, vz + z); }
		//$ @Override public VertexConsumer color(int r, int g, int b, int a) { return out.color(r, g, b, a); }
		//$ @Override public VertexConsumer uv(float u, float v) { return out.uv(u, v); }
		//$ @Override public VertexConsumer overlayCoords(int u, int v) { return out.overlayCoords(u, v); }
		//$ @Override public VertexConsumer uv2(int u, int v) { return out.uv2(u, v); }
		//$ @Override public VertexConsumer normal(float nx, float ny, float nz) { return out.normal(nx, ny, nz); }
		//$ @Override public void endVertex() { out.endVertex(); }
		//#if MC >= 1.17
		//$ @Override public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, a); }
		//$ @Override public void unsetDefaultColor() { out.unsetDefaultColor(); }
		//#endif
		//#endif
	}
	//#endif

	/** Yapıyı oyunun blok çizicisine dünya gibi gösterir: yerler yapının köşesine göre, ışık her yerde tam. */
	//#if MC >= 1.15
	private record View(Ghost ghost, Minecraft mc) implements net.minecraft.world.level.BlockAndTintGetter {
	//#else
	//$ private record View(Ghost ghost, Minecraft mc) implements net.minecraft.world.level.BlockAndBiomeGetter {
	//#endif
		@Override public BlockState getBlockState(BlockPos at) {
			return ghost.state(at.getX(), at.getY(), at.getZ()) instanceof BlockState s ? s : Blocks.AIR.defaultBlockState();
		}

		@Override public FluidState getFluidState(BlockPos at) { return getBlockState(at).getFluidState(); }
		@Override public BlockEntity getBlockEntity(BlockPos at) { return null; }
		@Override public int getBrightness(LightLayer layer, BlockPos at) { return 15; }
		//#if MC >= 1.16
		@Override public float getShade(Direction d, boolean shaded) { return !shaded ? 1 : d == Direction.DOWN ? 0.5f : d == Direction.UP ? 1 : d.getAxis() == Direction.Axis.Z ? 0.8f : 0.6f; }
		//#endif
		//#if MC >= 1.15
		@Override public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() { return mc.level.getLightEngine(); }
		@Override public int getRawBrightness(BlockPos at, int dark) { return 15; }
		@Override public int getBlockTint(BlockPos at, net.minecraft.world.level.ColorResolver color) { return mc.level == null ? -1 : mc.level.getBlockTint(at.offset(ghost.x, ghost.y, ghost.z), color); }
		//#else
		//$ @Override public net.minecraft.world.level.biome.Biome getBiome(BlockPos at) { return mc.level.getBiome(at.offset(ghost.x, ghost.y, ghost.z)); }
		//#endif
		//#if MC >= 1.17
		@Override public int getHeight() { return 512; }
		//#if MC >= 1.21.2
		@Override public int getMinY() { return 0; }
		//#else
		//$ @Override public int getMinBuildHeight() { return 0; }
		//#endif
		//#endif
	}
}
