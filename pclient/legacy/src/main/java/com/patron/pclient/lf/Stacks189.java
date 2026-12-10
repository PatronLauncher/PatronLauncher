package com.patron.pclient.lf;

import net.minecraft.item.ItemStack;

/** Eşya yığını farkları: 1.8.9'da boş yuva null ve sayı alandır, 1.12.2'de boş yığın ve getCount(). */
public final class Stacks189 {
	private Stacks189() {}

	public static int count(ItemStack s) {
		//#if MC >= 1.12
		//$ return s == null || s.isEmpty() ? 0 : s.getCount();
		//#else
		return s == null || s.getItem() == null ? 0 : s.count;
		//#endif
	}
}
