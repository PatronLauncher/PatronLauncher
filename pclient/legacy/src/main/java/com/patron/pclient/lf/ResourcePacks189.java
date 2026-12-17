package com.patron.pclient.lf;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.ResourcePackLoader;

import java.util.ArrayList;
import java.util.List;

/** Ayarlardaki paket listesini oyuna uygular (kaynak paketi ekranının "Bitti" düğmesiyle aynı adımlar). */
final class ResourcePacks189 {
	private ResourcePacks189() {}

	/** Paket listesinin açık tuttuğu zip dosyasını kapatır; yoksa Windows dosyayı sildirmez. */
	static void release(String name) {
		for (ResourcePackLoader.Entry e : MinecraftClient.getInstance().getResourcePackLoader().getAvailableResourcePacks())
			if (e.getName().equals(name)) e.close();
	}

	static void apply() {
		MinecraftClient mc = MinecraftClient.getInstance();
		ResourcePackLoader loader = mc.getResourcePackLoader();
		loader.initResourcePacks();
		List<ResourcePackLoader.Entry> selected = new ArrayList<>();
		for (String name : mc.options.resourcePacks)
			for (ResourcePackLoader.Entry e : loader.getAvailableResourcePacks())
				if (e.getName().equals(name)) selected.add(e);
		loader.setSelectedResourcePacks(selected);
		mc.reloadResources();
	}
}
