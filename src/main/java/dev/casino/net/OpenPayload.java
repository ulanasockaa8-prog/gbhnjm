package dev.casino.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.casino.CasinoMod;

/** Сервер -> клиент: открыть меню казино (и сообщить текущую серию побед). */
public record OpenPayload(int streak) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenPayload> TYPE = new CustomPacketPayload.Type<>(CasinoMod.id("open"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OpenPayload> CODEC = new StreamCodec<RegistryFriendlyByteBuf, OpenPayload>() {
		@Override
		public OpenPayload decode(RegistryFriendlyByteBuf buf) {
			return new OpenPayload(buf.readVarInt());
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, OpenPayload value) {
			buf.writeVarInt(value.streak());
		}
	};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
