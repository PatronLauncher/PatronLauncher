package com.patron.pclient.platform;

/** Minecraft video ayarlarından PClient'ın önerdiği kısım; sürüm katmanı oyunun ayarlarına yazar. */
public final class VideoSettings {
	private final int renderDistance, simulationDistance, maxFps;
	private final boolean vsync, fancyGraphics, fastClouds, reducedParticles, entityShadows, throttleOnlyWhenMinimized;

	public VideoSettings(int renderDistance, int simulationDistance, int maxFps, boolean vsync, boolean fancyGraphics,
		boolean fastClouds, boolean reducedParticles, boolean entityShadows, boolean throttleOnlyWhenMinimized) {
		this.renderDistance = renderDistance;
		this.simulationDistance = simulationDistance;
		this.maxFps = maxFps;
		this.vsync = vsync;
		this.fancyGraphics = fancyGraphics;
		this.fastClouds = fastClouds;
		this.reducedParticles = reducedParticles;
		this.entityShadows = entityShadows;
		this.throttleOnlyWhenMinimized = throttleOnlyWhenMinimized;
	}

	/** Görüş mesafesi (chunk). */
	public int renderDistance() { return renderDistance; }

	/** Simülasyon mesafesi (chunk). */
	public int simulationDistance() { return simulationDistance; }

	/** En yüksek FPS (260: sınırsız). */
	public int maxFps() { return maxFps; }

	public boolean vsync() { return vsync; }

	/** "Şık" grafik ön ayarı (Muhteşem değil). */
	public boolean fancyGraphics() { return fancyGraphics; }

	public boolean fastClouds() { return fastClouds; }

	public boolean reducedParticles() { return reducedParticles; }

	public boolean entityShadows() { return entityShadows; }

	/** Hareketsizlikte FPS yalnızca pencere küçültülünce sınırlanır (1 dakika sonra 30'a düşmez). */
	public boolean throttleOnlyWhenMinimized() { return throttleOnlyWhenMinimized; }

	@Override public boolean equals(Object o) {
		if (this == o) return true;
		if (!(o instanceof VideoSettings)) return false;
		VideoSettings v = (VideoSettings) o;
		return renderDistance == v.renderDistance && simulationDistance == v.simulationDistance && maxFps == v.maxFps && vsync == v.vsync
			&& fancyGraphics == v.fancyGraphics && fastClouds == v.fastClouds && reducedParticles == v.reducedParticles
			&& entityShadows == v.entityShadows && throttleOnlyWhenMinimized == v.throttleOnlyWhenMinimized;
	}

	@Override public int hashCode() {
		return java.util.Objects.hash(renderDistance, simulationDistance, maxFps, vsync, fancyGraphics, fastClouds, reducedParticles, entityShadows,
			throttleOnlyWhenMinimized);
	}

	@Override public String toString() {
		return "VideoSettings[render=" + renderDistance + ", simulation=" + simulationDistance + ", maxFps=" + maxFps + ", vsync=" + vsync + "]";
	}
}
