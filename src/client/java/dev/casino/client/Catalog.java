package dev.casino.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.casino.CasinoLogic;
import dev.casino.CasinoMod;

/** Список всех предметов игры для поиска приза (названия на языке игрока). */
final class Catalog {
	record Entry(Item item, String id, String name, String lname, ItemStack stack, int value) {
	}

	private static List<Entry> all;

	private Catalog() {
	}

	static synchronized List<Entry> all() {
		if (all == null) {
			List<Entry> list = new ArrayList<>();
			for (Item item : BuiltInRegistries.ITEM) {
				if (item == Items.AIR || item == CasinoMod.CHIP) {
					continue;
				}
				try {
					ItemStack stack = new ItemStack(item);
					String name = stack.getHoverName().getString();
					list.add(new Entry(item, CasinoLogic.idOf(item), name, norm(name), stack, CasinoLogic.value(item)));
				} catch (RuntimeException ignored) {
					// странный предмет — пропускаем
				}
			}
			list.sort(Comparator.comparing(Entry::lname));
			all = list;
		}
		return all;
	}

	static String norm(String s) {
		return s.toLowerCase(Locale.ROOT).replace('ё', 'е');
	}
}
