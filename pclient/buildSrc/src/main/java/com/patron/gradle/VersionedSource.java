package com.patron.gradle;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minecraft sürümüne göre kaynak satırı seçen küçük ön işlemci. Aynı uyarlama kaynağı birden çok Minecraft sürümü için
 * derlenir; kaynak dosyalar değişmez, her sürüm için derleme klasörüne işlenmiş bir kopya yazılır.
 *
 * <pre>
 * //#if MC >= 1.21.9
 * newCall(event);          // varsayılan sürüm (1.21.11) için yazılmış, düz kod
 * //#elif MC >= 1.21.6 &amp;&amp; MC &lt; 1.21.9
 * //$ middleCall(key);     // diğer sürümlerin kodu "//$ " ile yorum satırı olarak durur
 * //#else
 * //$ oldCall(key, mods);
 * //#endif
 * </pre>
 *
 * Seçilen daldaki "//$ " önekleri kaldırılır; seçilmeyen dallar ve yönerge satırları boş satır olur (hata mesajlarındaki
 * satır numaraları kaynakla aynı kalır). Koşullar: {@code MC <op> sürüm}, {@code &&} ve {@code ||} ile birleşir
 * (önce {@code &&}). Bloklar iç içe olabilir.
 */
public final class VersionedSource {
	private static final String IF = "//#if ";
	private static final String ELIF = "//#elif ";
	private static final String ELSE = "//#else";
	private static final String ENDIF = "//#endif";
	private static final String HIDDEN = "//$";

	private VersionedSource() {}

	/** Sürüm karşılaştırması: noktalı sayılar parça parça, eksik parça 0. */
	public static int compare(String a, String b) {
		String[] x = a.split("\\.");
		String[] y = b.split("\\.");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int p = i < x.length ? Integer.parseInt(x[i]) : 0;
			int q = i < y.length ? Integer.parseInt(y[i]) : 0;
			if (p != q) return Integer.compare(p, q);
		}
		return 0;
	}

	/**
	 * Sürüme göre ad değişiklikleri (ör. 1.21.11'deki Identifier, öncesinde ResourceLocation): yalnızca tam sözcükler
	 * değişir, böylece identifier() gibi yöntemler ve başka adların parçaları etkilenmez.
	 */
	public static String replace(String source, Map<String, String> words) {
		String out = source;
		for (Map.Entry<String, String> w : words.entrySet()) {
			// "regex:" önekli anahtar düzenli ifadedir: çağrı biçimi değişiklikleri için (ör. mc.gui.screen() → mc.screen).
			// "group:" önekli anahtar da düzenli ifadedir, değerdeki $1 gibi gruplar yakalanan metni taşır
			// (ör. p.blockPosition() → new BlockPos(p)).
			String key = w.getKey();
			if (key.startsWith(GROUP)) {
				out = out.replaceAll(key.substring(GROUP.length()), w.getValue());
				continue;
			}
			String pattern = key.startsWith(REGEX) ? key.substring(REGEX.length()) : "\\b" + Pattern.quote(key) + "\\b";
			out = out.replaceAll(pattern, Matcher.quoteReplacement(w.getValue()));
		}
		return out;
	}

	private static final String REGEX = "regex:";
	private static final String GROUP = "group:";

	/** Kaynağı verilen Minecraft sürümü için işler. */
	public static String process(String source, String mc) {
		StringBuilder out = new StringBuilder();
		walk(source, mc, out, null);
		return out.toString();
	}

	/**
	 * Kaynağın varsayılan sürüm için yazıldığını denetler (IDE'de kaynak olduğu gibi derlensin): o sürümde etkin olan
	 * satırlar "//$ " ile gizlenmemiş, etkin olmayanlar gizlenmiş olmalı. Boş satırlar serbesttir.
	 */
	public static List<String> lint(String source, String defaultMc) {
		List<String> problems = new ArrayList<>();
		walk(source, defaultMc, new StringBuilder(), problems);
		return problems;
	}

	/** Açık bir #if bloğu: dışarıdaki blok etkin mi, bir dal seçildi mi, şu anki dal etkin mi. */
	private static final class Block {
		final boolean outer;
		final int line;
		boolean taken;
		boolean active;
		boolean sawElse;

		Block(boolean outer, int line) {
			this.outer = outer;
			this.line = line;
		}
	}

	private static void walk(String source, String mc, StringBuilder out, List<String> problems) {
		String[] lines = source.split("\n", -1);
		Deque<Block> stack = new ArrayDeque<>();
		for (int i = 0; i < lines.length; i++) {
			String raw = lines[i];
			boolean cr = raw.endsWith("\r");
			String line = cr ? raw.substring(0, raw.length() - 1) : raw;
			String t = line.trim();
			int no = i + 1;
			boolean enclosing = stack.isEmpty() || stack.peek().active;
			boolean directive = true;
			if (t.startsWith(IF)) {
				Block b = new Block(enclosing, no);
				b.active = enclosing && condition(t.substring(IF.length()), mc, no);
				b.taken = b.active;
				stack.push(b);
			} else if (t.startsWith(ELIF)) {
				Block b = afterElse(top(stack, no, "#elif"), no, "#elif");
				boolean c = condition(t.substring(ELIF.length()), mc, no);
				b.active = b.outer && !b.taken && c;
				b.taken |= b.active;
			} else if (t.equals(ELSE)) {
				Block b = afterElse(top(stack, no, "#else"), no, "#else");
				b.sawElse = true;
				b.active = b.outer && !b.taken;
				b.taken = true;
			} else if (t.equals(ENDIF)) {
				top(stack, no, "#endif");
				stack.pop();
			} else {
				directive = false;
			}
			boolean active = !directive && (stack.isEmpty() || stack.peek().active);
			boolean hidden = !directive && t.startsWith(HIDDEN);
			if (problems != null && !directive && !t.isEmpty() && !stack.isEmpty()) {
				if (active && hidden) problems.add("satır " + no + ": varsayılan sürümde etkin ama gizli (//$)");
				if (!active && !hidden) problems.add("satır " + no + ": varsayılan sürümde etkin değil ama gizli değil (//$ eksik)");
			}
			if (active) out.append(hidden ? unhide(line) : line);
			if (cr) out.append('\r');
			if (i < lines.length - 1) out.append('\n');
		}
		if (!stack.isEmpty()) throw new IllegalArgumentException("satır " + stack.peek().line + ": kapanmayan #if");
	}

	private static Block top(Deque<Block> stack, int no, String what) {
		if (stack.isEmpty()) throw new IllegalArgumentException("satır " + no + ": #if olmadan " + what);
		return stack.peek();
	}

	private static Block afterElse(Block b, int no, String what) {
		if (b.sawElse) throw new IllegalArgumentException("satır " + no + ": #else'ten sonra " + what);
		return b;
	}

	private static String unhide(String line) {
		int at = line.indexOf(HIDDEN);
		String rest = line.substring(at + HIDDEN.length());
		return line.substring(0, at) + (rest.startsWith(" ") ? rest.substring(1) : rest);
	}

	private static boolean condition(String expr, String mc, int no) {
		for (String any : expr.split("\\|\\|")) {
			boolean all = true;
			for (String term : any.split("&&")) all &= term(term.trim(), mc, no);
			if (all) return true;
		}
		return false;
	}

	private static boolean term(String term, String mc, int no) {
		String[] p = term.split("\\s+");
		if (p.length != 3 || !p[0].equals("MC") || !p[2].matches("\\d+(\\.\\d+)*")) {
			throw new IllegalArgumentException("satır " + no + ": koşul anlaşılamadı: " + term);
		}
		int c = compare(mc, p[2]);
		switch (p[1]) {
			case ">=": return c >= 0;
			case ">": return c > 0;
			case "<=": return c <= 0;
			case "<": return c < 0;
			case "==": return c == 0;
			case "!=": return c != 0;
			default: throw new IllegalArgumentException("satır " + no + ": bilinmeyen işleç " + p[1]);
		}
	}
}
