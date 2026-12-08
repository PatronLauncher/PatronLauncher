package com.patron.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VersionedSourceTest {
	private static String run(String src, String mc) {
		return VersionedSource.process(src, mc);
	}

	@Test
	void comparesVersionsNumerically() {
		assertTrue(VersionedSource.compare("1.21.11", "1.21.9") > 0);
		assertTrue(VersionedSource.compare("1.21", "1.21.1") < 0);
		assertEquals(0, VersionedSource.compare("1.20.1", "1.20.1"));
		assertTrue(VersionedSource.compare("26.3", "1.21.11") > 0);
	}

	@Test
	void keepsTheActiveBranchAndUncommentsOlderCode() {
		String src = String.join("\n",
			"a();",
			"//#if MC >= 1.21.9",
			"\tnewCall(event);",
			"//#else",
			"\t//$ oldCall(key, mods);",
			"//#endif",
			"b();");
		assertEquals(String.join("\n", "a();", "", "\tnewCall(event);", "", "", "", "b();"), run(src, "1.21.11"));
		assertEquals(String.join("\n", "a();", "", "", "", "\toldCall(key, mods);", "", "b();"), run(src, "1.21.8"));
	}

	@Test
	void supportsElifAndCombinedConditions() {
		String src = String.join("\n",
			"//#if MC >= 1.21.6",
			"x = 3;",
			"//#elif MC >= 1.21 && MC < 1.21.6",
			"//$ x = 2;",
			"//#else",
			"//$ x = 1;",
			"//#endif");
		assertEquals("\nx = 3;\n\n\n\n\n", run(src, "1.21.8"));
		assertEquals("\n\n\nx = 2;\n\n\n", run(src, "1.21.4"));
		assertEquals("\n\n\n\n\nx = 1;\n", run(src, "1.20.1"));
	}

	@Test
	void supportsNestedBlocks() {
		String src = String.join("\n",
			"//#if MC >= 1.21",
			"//#if MC >= 1.21.9",
			"a();",
			"//#else",
			"//$ b();",
			"//#endif",
			"//#else",
			"//$ c();",
			"//#endif");
		assertEquals("\n\na();\n\n\n\n\n\n", run(src, "1.21.11"));
		assertEquals("\n\n\n\nb();\n\n\n\n", run(src, "1.21.4"));
		assertEquals("\n\n\n\n\n\n\nc();\n", run(src, "1.20.1"));
	}

	@Test
	void rejectsUnbalancedBlocksWithTheLineNumber() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> run("//#if MC >= 1.21\nx();", "1.21.1"));
		assertTrue(e.getMessage().contains("1"), e.getMessage());
		assertThrows(IllegalArgumentException.class, () -> run("//#endif", "1.21.1"));
		assertThrows(IllegalArgumentException.class, () -> run("//#if MC >= 1.21\n//#else\n//#elif MC >= 1.20\n//#endif", "1.21.1"));
		assertThrows(IllegalArgumentException.class, () -> run("//#if MC >= 1.21\n//#else\n//#else\n//#endif", "1.21.1"));
		assertThrows(IllegalArgumentException.class, () -> run("//#if MINECRAFT >= 1.21\n//#endif", "1.21.1"));
	}

	@Test
	void lintRequiresSourceToBeWrittenForTheDefaultVersion() {
		String good = "//#if MC >= 1.21.9\nnewCall();\n//#else\n//$ oldCall();\n//#endif";
		assertEquals(List.of(), VersionedSource.lint(good, "1.21.11"));
		String activeCommented = "//#if MC >= 1.21.9\n//$ newCall();\n//#endif";
		assertEquals(1, VersionedSource.lint(activeCommented, "1.21.11").size());
		String inactivePlain = "//#if MC < 1.21.9\noldCall();\n//#endif";
		assertEquals(1, VersionedSource.lint(inactivePlain, "1.21.11").size());
	}

	@Test
	void replacesWholeWordsOnly() {
		Map<String, String> swap = Map.of("Identifier", "ResourceLocation");
		String src = "import net.minecraft.resources.Identifier;\nIdentifier id = Identifier.parse(p); preset.identifier(); MyIdentifierX x;";
		assertEquals("import net.minecraft.resources.ResourceLocation;\nResourceLocation id = ResourceLocation.parse(p); preset.identifier(); MyIdentifierX x;",
			VersionedSource.replace(src, swap));
	}

	@Test
	void regexKeysReplaceCallShapes() {
		Map<String, String> swap = new java.util.LinkedHashMap<>();
		swap.put("regex:\\.gui\\.screen\\(\\)", ".screen");
		swap.put("regex:\\.gui\\.setScreen\\(", ".setScreen(");
		String src = "if (mc.gui.screen() != null) mc().gui.setScreen(null); mc.gui.screenshot(); x.gui.screen()";
		assertEquals("if (mc.screen != null) mc().setScreen(null); mc.gui.screenshot(); x.screen", VersionedSource.replace(src, swap));
	}

	@Test
	void groupKeysReuseCapturedText() {
		Map<String, String> swap = new java.util.LinkedHashMap<>();
		swap.put("group:([\\w.]+)\\.blockPosition\\(\\)", "new BlockPos($1)");
		String src = "a(mc.player.blockPosition().getX(), p.blockPosition()); cost $1";
		assertEquals("a(new BlockPos(mc.player).getX(), new BlockPos(p)); cost $1", VersionedSource.replace(src, swap));
	}
}
