package com.patron.pclient.platform;

import com.patron.pclient.builds.BlockDef;
import com.patron.pclient.builds.Ghost;
import java.io.IOException;

/**
 * Yapı atölyesinin dünyayla bağı: blokları okur, hayaleti çizer, oyuncunun kendi dünyasında blok koyar. Blok durumu ve dünya
 * oyunun kendi nesneleridir. Üst bölüm ana iş parçacığında, alt bölüm kendi dünyasının sunucu iş parçacığında çağrılır.
 */
public interface WorldPort extends Ghost.Painter {
	/** Oyuncunun gördüğü dünyadaki blok durumu; bölge yüklenmemişse null. */
	Object block(int x, int y, int z);

	/** Oyuncu oraya doğrudan blok koyabilir mi (hava, ot, su). */
	boolean open(Object state);

	/** Blok durumunun adı ve özellikleri. */
	BlockDef describe(Object state);

	/** Dünyanın en alt blok katmanı ve en üst katmanın bir üstü. */
	int bottom();

	int top();

	/** Oyuncunun üstündeki bu eşyadan (Game.item yığını) kaç tane var. */
	int carried(Object stack);

	/** Oyuncunun bakışını fareyle çevrilmiş gibi döndürür. */
	void turn(double dx, double dy);

	/**
	 * Önizlemenin doku araması için bloğun oyundaki blok durumu dosyası ve anahtarı {dosya, "a=b,c=d"}; null: blok adı ve
	 * özellikleri aynen kullanılır (yeni sürümler). Eski sürümlerde adlar ve özellikler farklıdır.
	 */
	default String[] model(BlockDef def) { return null; }

	/** Oyuncu yaratıcı kipte mi (kolay yerleştirmede envanterden eşya alınmaz). */
	default boolean creative() { return false; }

	/** Bu eşya kısayol çubuğundaysa o yuva seçilir (oyunun kendi tekerlek seçimi gibi); seçildiyse true. */
	default boolean select(Object stack) { return false; }

	/** Oyuncunun eli sallanır (blok koyma görünüşü). */
	default void swing() {}

	/**
	 * Kolay yerleştirmede eşyayı ele alır: kısayol çubuğundaysa o yuva seçilir, envanterdeyse seçili yuvayla yer değiştirir (oyunun
	 * envanter tıklamasıyla; her sunucuda geçerli), yaratıcı kipte yoksa verilir. Eşya artık eldeyse true.
	 */
	default boolean pick(Object stack) { return select(stack); }

	/** Elde bir blok eşyası var mı (yanlış yere koymayı engellerken: yiyecek, kova gibi şeyler engellenmez). */
	default boolean holdsBlock() { return false; }

	/** Eldeki blok eşyasının bloğu (varsayılan hali); yoksa null. Yapı yerinde düzenlenirken eklenen blok. */
	default BlockDef heldBlock() { return null; }

	/**
	 * Başka sunucularda kolay yerleştirme: oyunun kendi "bloğa sağ tık" paketi, hedef hücrenin kendisine gönderilir (boş hücreye
	 * tıklamak oyunda bloğu tam oraya koyar). face: tıklanan yüz (Boxes yönleri), hy: tıklanan yerin hücre içindeki yüksekliği.
	 */
	default void useOn(int x, int y, int z, int face, double hy) {}

	/** Oyuncunun kendi dünyasında, bulunduğu boyutun sunucu tarafı; başkasının sunucusunda null. */
	Object level();

	/** İşi kendi dünyasının sunucu iş parçacığında çalıştırır. */
	void server(Runnable job);

	// --- Sunucu iş parçacığında ---

	/** Dünyadaki blok durumu (gerekirse bölge yüklenir); dünya sınırının dışında null. */
	Object at(Object level, int x, int y, int z);

	/** Sandık, tabela gibi blokların içeriği (NBT); yoksa null. */
	byte[] contents(Object level, int x, int y, int z) throws IOException;

	/** Bloğu komşuları etkilemeden, eşya düşürmeden koyar. */
	void put(Object level, int x, int y, int z, Object state, byte[] contents) throws IOException;

	/**
	 * Kolay yerleştirme: yer hâlâ boşsa bloğu oyunun kendi koyuşu gibi (komşular güncellenir, ses çıkar) koyar; consume ise
	 * oyuncunun envanterinden bir tane alınır, yoksa hiçbir şey yapılmaz.
	 */
	default void place(Object level, int x, int y, int z, Object state, Object stack, boolean consume) {}

	/** Bloklar konduktan sonra yapılacak ışık hesabı; box {x1, y1, z1, x2, y2, z2} (son üçü dışta). Oyun ışığı kendisi hesaplıyorsa null. */
	default Relight relight(Object level, int[] box) { return null; }

	/** Dilim dilim yapılan ışık hesabı. */
	interface Relight {
		/** Verilen ana (System.nanoTime) kadar çalışır; bitince true. */
		boolean step(long until);

		/** 0–1 arası ilerleme. */
		float part();
	}

	/** Geri alma dosyasındaki yazılışı. */
	default String write(Object state) { return describe(state).toString(); }

	/** {@link #write} metninden blok durumu; bu sürümde yoksa null. */
	default Object read(String text) {
		BlockDef def = BlockDef.parse(text);
		return has(def.name) ? state(def) : null;
	}
}
