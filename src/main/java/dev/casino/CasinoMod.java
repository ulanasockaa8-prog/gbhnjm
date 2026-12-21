package dev.casino;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import dev.casino.net.DoublePayload;
import dev.casino.net.OpenPayload;
import dev.casino.net.PlayPayload;
import dev.casino.net.ResultPayload;

public class CasinoMod implements ModInitializer {
	public static final String MOD_ID = "casino";

	public static Item CHIP;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		// Предмет-казино (ПКМ открывает меню)
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("casino_chip"));
		CHIP = Registry.register(BuiltInRegistries.ITEM, key,
				new CasinoChipItem(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.EPIC)));

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(tab -> tab.accept(CHIP));

		// Пакеты клиент <-> сервер
		PayloadTypeRegistry.clientboundPlay().register(OpenPayload.TYPE, OpenPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ResultPayload.TYPE, ResultPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PlayPayload.TYPE, PlayPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(DoublePayload.TYPE, DoublePayload.CODEC);

		CasinoServer.init();
	}
}
