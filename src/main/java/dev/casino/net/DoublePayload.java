package dev.casino.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.casino.CasinoMod;

/** Клиент -> сервер: «удвоить или ничего» с только что выигранным призом. */
public record DoublePayload(String itemId, int amount) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<DoublePayload> TYPE = new CustomPacketPayload.Type<>(CasinoMod.id("double"));

	public static final StreamCodec<RegistryFriendlyByteBuf, DoublePayload> CODEC = new StreamCodec<RegistryFriendlyByteBuf, DoublePayload>() {
		@Override
		public DoublePayload decode(RegistryFriendlyByteBuf buf) {
			return new DoublePayload(buf.readUtf(), buf.readVarInt());
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, DoublePayload value) {
			buf.writeUtf(value.itemId());
			buf.writeVarInt(value.amount());
		}
	};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
