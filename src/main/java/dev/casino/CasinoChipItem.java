package dev.casino;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.casino.net.OpenPayload;

public class CasinoChipItem extends Item {
	public CasinoChipItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player user, InteractionHand hand) {
		if (level.isClientSide()) {
			return InteractionResult.PASS;
		}
		if (user instanceof ServerPlayer player) {
			ServerPlayNetworking.send(player, new OpenPayload(CasinoServer.streakOf(player)));
		}
		return InteractionResult.SUCCESS;
	}
}
