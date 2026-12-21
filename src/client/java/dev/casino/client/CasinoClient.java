package dev.casino.client;

import net.minecraft.client.Minecraft;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.casino.net.OpenPayload;
import dev.casino.net.ResultPayload;

public class CasinoClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(OpenPayload.TYPE, (payload, context) -> {
			context.client().gui.setScreen(new CasinoScreen(payload.streak()));
		});
		ClientPlayNetworking.registerGlobalReceiver(ResultPayload.TYPE, (payload, context) -> {
			if (Minecraft.getInstance().gui.screen() instanceof CasinoScreen screen) {
				screen.onResult(payload);
			}
		});
	}
}
