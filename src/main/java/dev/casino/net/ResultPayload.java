package dev.casino.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import dev.casino.CasinoMod;

/**
 * Сервер -> клиент: итог кручения. Если error не пустой — ничего не произошло, просто показать сообщение.
 * zone — ширина зелёной зоны (в делениях из 40), stop — деление, где остановится бегунок.
 */
public record ResultPayload(String error, boolean won, boolean isDouble, int zone, int stop, String betId, int betAmount,
		String prizeId, int prizeAmount, int streak, int prevStreak, int chancePermille) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ResultPayload> TYPE = new CustomPacketPayload.Type<>(CasinoMod.id("result"));

	public static ResultPayload error(String message) {
		return new ResultPayload(message, false, false, 1, 0, "", 0, "", 0, 0, 0, 0);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, ResultPayload> CODEC = new StreamCodec<RegistryFriendlyByteBuf, ResultPayload>() {
		@Override
		public ResultPayload decode(RegistryFriendlyByteBuf buf) {
			String error = buf.readUtf();
			boolean won = buf.readBoolean();
			boolean isDouble = buf.readBoolean();
			int zone = buf.readVarInt();
			int stop = buf.readVarInt();
			String betId = buf.readUtf();
			int betAmount = buf.readVarInt();
			String prizeId = buf.readUtf();
			int prizeAmount = buf.readVarInt();
			int streak = buf.readVarInt();
			int prevStreak = buf.readVarInt();
			int chance = buf.readVarInt();
			return new ResultPayload(error, won, isDouble, zone, stop, betId, betAmount, prizeId, prizeAmount, streak, prevStreak, chance);
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, ResultPayload v) {
			buf.writeUtf(v.error());
			buf.writeBoolean(v.won());
			buf.writeBoolean(v.isDouble());
			buf.writeVarInt(v.zone());
			buf.writeVarInt(v.stop());
			buf.writeUtf(v.betId());
			buf.writeVarInt(v.betAmount());
			buf.writeUtf(v.prizeId());
			buf.writeVarInt(v.prizeAmount());
			buf.writeVarInt(v.streak());
			buf.writeVarInt(v.prevStreak());
			buf.writeVarInt(v.chancePermille());
		}
	};

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
