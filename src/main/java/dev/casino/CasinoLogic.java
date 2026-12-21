package dev.casino;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Общая логика клиента и сервера: стоимость предметов в очках, шансы, серия побед. */
public final class CasinoLogic {
	public static final double MAX_CHANCE = 0.95;
	public static final double MIN_CHANCE = 0.01;
	public static final double STREAK_BONUS = 0.03; // +3 процента за каждую победу подряд
	public static final int STREAK_CAP = 5; // максимум +15 процентов
	public static final double DOUBLE_CHANCE = 0.45; // шанс в «удвоить или ничего»
	public static final int MAX_PRIZE = 2304;
	public static final int SLOTS = 40; // делений на полосе бегунка

	private static final Map<String, Integer> EXACT = new HashMap<>();
	private static final String[] KW_NAMES = {
		"netherite",
		"diamond",
		"emerald",
		"gold",
		"iron",
		"copper",
		"lapis",
		"redstone",
		"quartz",
		"amethyst",
		"spawn_egg",
		"shulker_box",
		"music_disc",
		"banner_pattern",
		"smithing_template",
		"armor_trim",
		"pottery_sherd",
		"_head",
		"skull",
		"spawner",
		"command_block",
		"potion",
		"log",
		"planks",
		"wool",
		"glass",
		"leather",
		"wood"
	};
	private static final int[] KW_VALUES = {600, 120, 60, 30, 20, 6, 8, 5, 6, 8, 250, 150, 120, 40, 80, 80, 15, 300, 300, 5000, 6000, 15, 3, 2, 2, 3, 5, 3};

	static {
		EXACT.put("dirt", 1);
		EXACT.put("cobblestone", 1);
		EXACT.put("stone", 1);
		EXACT.put("sand", 1);
		EXACT.put("gravel", 1);
		EXACT.put("netherrack", 1);
		EXACT.put("cobbled_deepslate", 1);
		EXACT.put("stick", 1);
		EXACT.put("coal", 4);
		EXACT.put("charcoal", 3);
		EXACT.put("string", 3);
		EXACT.put("flint", 2);
		EXACT.put("bone", 3);
		EXACT.put("gunpowder", 8);
		EXACT.put("slime_ball", 8);
		EXACT.put("bread", 6);
		EXACT.put("apple", 6);
		EXACT.put("cooked_beef", 8);
		EXACT.put("cooked_porkchop", 8);
		EXACT.put("iron_ingot", 20);
		EXACT.put("gold_ingot", 30);
		EXACT.put("copper_ingot", 5);
		EXACT.put("raw_iron", 15);
		EXACT.put("raw_gold", 22);
		EXACT.put("raw_copper", 4);
		EXACT.put("diamond", 120);
		EXACT.put("emerald", 60);
		EXACT.put("lapis_lazuli", 8);
		EXACT.put("redstone", 5);
		EXACT.put("quartz", 6);
		EXACT.put("amethyst_shard", 8);
		EXACT.put("ender_pearl", 25);
		EXACT.put("blaze_rod", 30);
		EXACT.put("ghast_tear", 80);
		EXACT.put("phantom_membrane", 30);
		EXACT.put("shulker_shell", 120);
		EXACT.put("golden_apple", 150);
		EXACT.put("enchanted_golden_apple", 1000);
		EXACT.put("golden_carrot", 30);
		EXACT.put("obsidian", 20);
		EXACT.put("crying_obsidian", 40);
		EXACT.put("ancient_debris", 200);
		EXACT.put("netherite_scrap", 180);
		EXACT.put("netherite_ingot", 800);
		EXACT.put("nether_star", 1500);
		EXACT.put("totem_of_undying", 700);
		EXACT.put("elytra", 1000);
		EXACT.put("trident", 600);
		EXACT.put("heart_of_the_sea", 500);
		EXACT.put("echo_shard", 150);
		EXACT.put("recovery_compass", 400);
		EXACT.put("disc_fragment_5", 80);
		EXACT.put("nautilus_shell", 60);
		EXACT.put("beacon", 2000);
		EXACT.put("conduit", 800);
		EXACT.put("dragon_egg", 4000);
		EXACT.put("dragon_head", 1500);
		EXACT.put("enchanted_book", 100);
		EXACT.put("experience_bottle", 40);
		EXACT.put("sponge", 60);
		EXACT.put("sea_lantern", 20);
		EXACT.put("end_crystal", 300);
		EXACT.put("anvil", 80);
		EXACT.put("enchanting_table", 300);
		EXACT.put("netherite_upgrade_smithing_template", 400);
		EXACT.put("sculk_catalyst", 120);
		EXACT.put("sculk_shrieker", 120);
		EXACT.put("command_block", 6000);
		EXACT.put("chain_command_block", 6000);
		EXACT.put("repeating_command_block", 6000);
		EXACT.put("bedrock", 6000);
		EXACT.put("barrier", 6000);
		EXACT.put("structure_block", 6000);
		EXACT.put("structure_void", 6000);
		EXACT.put("jigsaw", 6000);
		EXACT.put("border_block", 6000);
		EXACT.put("allow", 3000);
		EXACT.put("deny", 3000);
		EXACT.put("light_block", 3000);
		EXACT.put("spawner", 5000);
		EXACT.put("mob_spawner", 5000);
	}

	private CasinoLogic() {
	}

	/** Стоимость предмета в очках (правь таблицу EXACT / KW_* выше). */
	public static int value(Item item) {
		return value(BuiltInRegistries.ITEM.getKey(item).getPath());
	}

	public static int value(String path) {
		Integer v = EXACT.get(path);
		if (v != null) {
			return v;
		}
		for (int i = 0; i < KW_NAMES.length; i++) {
			if (path.contains(KW_NAMES[i])) {
				return KW_VALUES[i];
			}
		}
		return 2;
	}

	/** Базовый шанс: при равной стоимости 50 процентов, чем дороже приз относительно ставки, тем ниже. */
	public static double baseChance(long betValue, long prizeValue) {
		double r = (double) betValue / (double) Math.max(1, prizeValue);
		return Math.min(MAX_CHANCE, Math.max(MIN_CHANCE, 0.5 * Math.pow(r, 1.2)));
	}

	public static double streakBonus(int streak) {
		return STREAK_BONUS * Math.min(streak, STREAK_CAP);
	}

	public static double totalChance(long betValue, long prizeValue, int streak) {
		return Math.min(MAX_CHANCE, baseChance(betValue, prizeValue) + streakBonus(streak));
	}

	private static Map<String, Item> byId;

	/** Поиск предмета по id вида minecraft:diamond (null, если такого нет). */
	public static synchronized Item itemById(String id) {
		if (byId == null) {
			byId = new HashMap<>();
			for (Item item : BuiltInRegistries.ITEM) {
				byId.put(BuiltInRegistries.ITEM.getKey(item).toString(), item);
			}
		}
		Item item = byId.get(id);
		return item == Items.AIR ? null : item;
	}

	public static String idOf(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}
}
