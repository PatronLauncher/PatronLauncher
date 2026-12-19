package com.patron.pclient.cosmetics;

/** Vitrinde giydirilen bir kozmetik: oyundaki dosyaların ekran için çözülmüş hali. */
public final class Dress {
	public final String id, slot;
	/** Pelerinde null: şekli bellidir, yalnızca dokusu vardır. */
	final CosmeticPack pack;
	final Pixels texture, glow;
	/** Emote'ta oyuncunun hareketi; diğerlerinde null. */
	final Emote emote;

	Dress(String id, String slot, CosmeticPack pack, Pixels texture, Pixels glow) {
		this.id = id;
		this.slot = slot;
		this.pack = pack;
		this.texture = texture;
		this.glow = glow;
		emote = null;
	}

	Dress(String id, Emote emote) {
		this.id = id;
		slot = "emote";
		pack = null;
		texture = glow = null;
		this.emote = emote;
	}

	/** Giyilmez: oyuncunun kendi hareketidir. */
	public boolean emote() { return emote != null; }

	/** Durağan resimde gösterilecek an (saniye). */
	public double still() { return emote == null ? 0.4 : emote.peak(); }

	/** Oyuncunun çevresindeki ışık: yerdeki halkası görünsün diye vitrinde yukarıdan bakılır. */
	public boolean aura() { return slot.equals("aura"); }

	/** Oyuncunun yanında durur, giyilmez. */
	public boolean pet() { return slot.equals("pet"); }

	/** Oyuncunun arkasında duran kozmetik mi (vitrin oyuncuyu arkadan gösterir). */
	public static boolean behind(String slot) { return slot.equals("cape") || slot.equals("wings") || slot.equals("back"); }
}
