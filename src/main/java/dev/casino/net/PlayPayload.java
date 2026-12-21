package dev.casino.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.casino.CasinoMod;

/** Клиент -> сервер: крутить. Ставка берётся из слота инвентаря, приз выбран в поиске. */
public record PlayPayload(int betSlot, int betAmount, String prizeId, int prizeAmount) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PlayPayload> TYPE = new CustomPacketPayload.Type<>(CasinoMod.id("play"));

	public static final StreamCodec<RegistryFriendlyByteBuf, PlayPayload> CODEC = new StreamCodec<RegistryFriendlyByteBuf, PlayPayload>() {
		@Override
		public PlayPayload decode(RegistryFriendlyByteBuf buf) {
			return new PlayPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt());
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, PlayPayload value) {
			buf.writeVarInt(value.betSlot());
			buf.writeVarInt(value.betAmount());
			buf.writeUtf(value.prizeId());
			buf.writeVarInt(value.prizeAmount());
		}
	};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
