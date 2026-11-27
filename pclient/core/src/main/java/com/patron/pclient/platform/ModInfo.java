package com.patron.pclient.platform;

import java.util.Map;

/** Yüklü bir mod (mod listesi ekranı için). kind: "mod" | "library" | "game". */
public final class ModInfo {
	public final String id, name, version, description, kind, authors, license;
	/** "homepage" / "sources" / "issues" → adres (yalnızca olanlar). */
	public final Map<String, String> links;
	public final boolean hasIcon;

	public ModInfo(String id, String name, String version, String description, String kind, String authors, String license, Map<String, String> links, boolean hasIcon) {
		this.id = id;
		this.name = name;
		this.version = version;
		this.description = description;
		this.kind = kind;
		this.authors = authors;
		this.license = license;
		this.links = links;
		this.hasIcon = hasIcon;
	}
}
