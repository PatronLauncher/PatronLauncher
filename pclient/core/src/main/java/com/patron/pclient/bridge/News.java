package com.patron.pclient.bridge;

import com.patron.pclient.util.Lists;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Launcher'ın indirdiği Minecraft haberleri. Launcher'dan yeni geldiyse kısa aralıklarla yeniden sorulur. */
public final class News {
	public static final class Article {
		private final String title;
		private final String date;
		private final String url;
		private final String image;

		public Article(String title, String date, String url, String image) {
			this.title = title;
			this.date = date;
			this.url = url;
			this.image = image;
		}

		public String title() { return title; }

		public String date() { return date; }

		public String url() { return url; }

		public String image() { return image; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Article)) return false;
			Article other = (Article) o;
			return java.util.Objects.equals(title, other.title) && java.util.Objects.equals(date, other.date) && java.util.Objects.equals(url, other.url) && java.util.Objects.equals(image, other.image);
		}

		@Override public int hashCode() { return java.util.Objects.hash(title, date, url, image); }

		@Override public String toString() { return "Article[" + "title=" + title + ", " + "date=" + date + ", " + "url=" + url + ", " + "image=" + image + "]"; }

		/** Görsel, launcher'ın ürettiği PNG veri adresidir. */
		public byte[] pixels() {
			return Base64.getDecoder().decode(image.substring(image.indexOf(',') + 1));
		}
	
	}

	private static final long RETRY_MS = 4000;
	private static volatile List<Article> articles = Lists.of();
	private static volatile boolean pending;
	private static long nextAt;

	private News() {}

	public static List<Article> articles() {
		long now = System.currentTimeMillis();
		if (articles.isEmpty() && !pending && now >= nextAt) {
			pending = true;
			nextAt = now + RETRY_MS;
			Bridge.get("/v1/news").whenComplete((reply, failure) -> {
				pending = false;
				if (failure == null) articles = parse(reply);
			});
		}
		return articles;
	}

	private static List<Article> parse(JsonElement reply) {
		List<Article> out = new ArrayList<>();
		for (JsonElement e : reply.getAsJsonObject().getAsJsonArray("articles")) {
			JsonObject o = e.getAsJsonObject();
			String url = o.get("url").getAsString();
			if (!url.startsWith("https://")) continue;
			String image = o.get("image") == null || o.get("image").isJsonNull() ? "" : o.get("image").getAsString();
			out.add(new Article(o.get("title").getAsString(), o.get("date").getAsString(), url, image));
		}
		return out;
	}
}
