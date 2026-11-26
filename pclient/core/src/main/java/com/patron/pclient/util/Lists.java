package com.patron.pclient.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** List.of / Set.of / Map.of (Java 9) karşılıkları: değiştirilemez koleksiyonlar, Java 8. */
public final class Lists {
	private Lists() {}

	@SafeVarargs
	public static <T> List<T> of(T... items) {
		return items.length == 0 ? Collections.<T>emptyList() : Collections.unmodifiableList(new ArrayList<>(Arrays.asList(items)));
	}

	public static <T> List<T> copyOf(java.util.Collection<? extends T> items) {
		return Collections.unmodifiableList(new ArrayList<>(items));
	}

	@SafeVarargs
	public static <T> Set<T> setOf(T... items) {
		return items.length == 0 ? Collections.<T>emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(items)));
	}

	public static <K, V> Map<K, V> mapOf() { return Collections.emptyMap(); }

	public static <K, V> Map<K, V> mapOf(K k1, V v1) { return map(k1, v1); }

	public static <K, V> Map<K, V> mapOf(K k1, V v1, K k2, V v2) { return map(k1, v1, k2, v2); }

	public static <K, V> Map<K, V> mapOf(K k1, V v1, K k2, V v2, K k3, V v3) { return map(k1, v1, k2, v2, k3, v3); }

	public static <K, V> Map<K, V> mapOf(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4) { return map(k1, v1, k2, v2, k3, v3, k4, v4); }

	public static <K, V> Map<K, V> mapOf(K k1, V v1, K k2, V v2, K k3, V v3, K k4, V v4, K k5, V v5) {
		return map(k1, v1, k2, v2, k3, v3, k4, v4, k5, v5);
	}

	/** Map.entry (Java 9) karşılığı. */
	public static <K, V> Map.Entry<K, V> entry(K key, V value) { return new java.util.AbstractMap.SimpleImmutableEntry<>(key, value); }

	/** Map.ofEntries (Java 9) karşılığı; sıra korunur. */
	@SafeVarargs
	public static <K, V> Map<K, V> mapOfEntries(Map.Entry<? extends K, ? extends V>... entries) {
		Map<K, V> out = new LinkedHashMap<>();
		for (Map.Entry<? extends K, ? extends V> e : entries) out.put(e.getKey(), e.getValue());
		return Collections.unmodifiableMap(out);
	}

	@SuppressWarnings("unchecked")
	private static <K, V> Map<K, V> map(Object... kv) {
		Map<K, V> out = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) out.put((K) kv[i], (V) kv[i + 1]);
		return Collections.unmodifiableMap(out);
	}
}
