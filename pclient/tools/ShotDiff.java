import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/**
 * DevShots ekran görüntülerini referansla karşılaştırır (PClient'ta görünür bir şey değişmedi mi?).
 * Kullanım: java pclient/tools/ShotDiff.java <yeni> <referans> <referans2> [<referans3> ...]
 * Referanslar değişmemiş koddan alınmış çekimlerdir: referanslardan herhangi ikisi arasında zaten farklı olan pikseller
 * (hareketli arka plan, fare imleci, ağdan gelen içerik) 3 piksel genişletilerek maskelenir ve karşılaştırmaya girmez. Bir piksel, herhangi bir kanalı 8'den fazla
 * farklıysa "farklı" sayılır; görüntü, maskelenmemiş piksellerin en çok %0,5'i farklıysa eşleşir.
 * Fark olan her görüntü için yeni klasöre diff-<ad>.png yazılır (farklar kırmızı, maske mavi). Fark varsa çıkış kodu 1.
 * shotdiff-eye.txt'teki ekranlar (oyun dünyası ya da ağdan gelen canlı içerik görünenler) başarısız sayılmaz, "EYE" olarak
 * listelenir: bunlara gözle bakılır.
 */
public class ShotDiff {
	static final int CHANNEL = 8;
	static final double MAX_RATIO = 0.005;

	public static void main(String[] args) throws Exception {
		if (args.length < 3) {
			System.err.println("usage: java ShotDiff.java <current> <baseline> <baseline2> [<baseline3> ...]");
			System.exit(2);
		}
		File cur = new File(args[0]), base = new File(args[1]);
		java.util.Set<String> eye = new java.util.HashSet<>();
		for (String path : new String[] { "pclient/tools/shotdiff-eye.txt", "tools/shotdiff-eye.txt" }) {
			File f = new File(path);
			if (f.isFile())
				for (String l : java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8))
					if (!l.trim().isEmpty() && !l.trim().startsWith("#")) eye.add(l.trim());
		}
		File[] files = base.listFiles((d, n) -> n.endsWith(".png") && !n.startsWith("diff-"));
		if (files == null || files.length == 0) {
			System.err.println("no PNGs in " + base);
			System.exit(2);
		}
		Arrays.sort(files);
		int bad = 0;
		for (File b : files) {
			String name = b.getName();
			File c = new File(cur, name);
			if (!c.isFile()) {
				System.out.println("MISSING " + name);
				bad++;
				continue;
			}
			BufferedImage x = ImageIO.read(b), y = ImageIO.read(c);
			if (x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) {
				System.out.printf("DIFF    %s size %dx%d vs %dx%d%n", name, x.getWidth(), x.getHeight(), y.getWidth(), y.getHeight());
				bad++;
				continue;
			}
			boolean[][] mask = mask(x, args, name);
			BufferedImage out = new BufferedImage(x.getWidth(), x.getHeight(), BufferedImage.TYPE_INT_RGB);
			long differing = 0, masked = 0;
			for (int j = 0; j < x.getHeight(); j++)
				for (int i = 0; i < x.getWidth(); i++) {
					int p = x.getRGB(i, j);
					if (mask[j][i]) {
						masked++;
						out.setRGB(i, j, 0x0000A0);
						continue;
					}
					boolean diff = differs(p, y.getRGB(i, j));
					if (diff) differing++;
					out.setRGB(i, j, diff ? 0xFF0000 : (p & 0xFEFEFE) >>> 1);
				}
			long area = (long) x.getWidth() * x.getHeight(), compared = Math.max(1, area - masked);
			double ratio = differing / (double) compared;
			// Görüntünün %80'inden fazlası maskelendiyse kıyaslanacak yer kalmamıştır: gözle bakılır.
			boolean ok = ratio <= MAX_RATIO, eyeOnly = !ok && (eye.contains(name) || masked > area * 0.8);
			System.out.printf("%-7s %s %.3f%% (masked %.0f%%)%n", ok ? "OK" : eyeOnly ? "EYE" : "DIFF", name, ratio * 100, masked * 100.0 / area);
			if (eyeOnly) {
				ImageIO.write(out, "png", new File(cur, "diff-" + name));
				continue;
			}
			if (!ok) {
				bad++;
				ImageIO.write(out, "png", new File(cur, "diff-" + name));
			}
		}
		System.out.println(bad == 0 ? "ALL MATCH" : bad + " DIFFERENT");
		System.exit(bad == 0 ? 0 : 1);
	}

	/** Referanslar arasında değişen pikseller, 3 piksel genişletilmiş. */
	static boolean[][] mask(BufferedImage x, String[] args, String name) throws Exception {
		int w = x.getWidth(), h = x.getHeight(), grow = 3;
		boolean[][] raw = new boolean[h][w], out = new boolean[h][w];
		for (int k = 2; k < args.length; k++) {
			File f = new File(args[k], name);
			if (!f.isFile()) continue;
			BufferedImage z = ImageIO.read(f);
			if (z.getWidth() != w || z.getHeight() != h) continue;
			for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) if (differs(x.getRGB(i, j), z.getRGB(i, j))) raw[j][i] = true;
		}
		for (int j = 0; j < h; j++)
			for (int i = 0; i < w; i++)
				if (raw[j][i])
					for (int dj = -grow; dj <= grow; dj++)
						for (int di = -grow; di <= grow; di++) {
							int y = j + dj, xx = i + di;
							if (y >= 0 && y < h && xx >= 0 && xx < w) out[y][xx] = true;
						}
		return out;
	}

	static boolean differs(int p, int q) {
		for (int s = 0; s < 32; s += 8) if (Math.abs((p >>> s & 0xFF) - (q >>> s & 0xFF)) > CHANNEL) return true;
		return false;
	}
}
