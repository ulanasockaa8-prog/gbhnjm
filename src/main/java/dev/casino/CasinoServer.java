package dev.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import dev.casino.net.DoublePayload;
import dev.casino.net.PlayPayload;
import dev.casino.net.ResultPayload;

/** Серверная часть: все решения (ставка, шанс, выигрыш) принимаются здесь, клиенту доверять нельзя. */
public final class CasinoServer {
	private static final Map<UUID, Integer> STREAKS = new HashMap<>();
	private static final Map<UUID, Long> BUSY_UNTIL = new HashMap<>();
	/** Сколько миллисекунд клиент проигрывает анимацию, пока новые ставки не принимаются. */
	private static final long ANIM_MS = 5600;
	/** Приз дороже этого (в очках) объявляется на весь сервер. */
	private static final long BROADCAST_VALUE = 1000;

	private CasinoServer() {
	}

	public static int streakOf(ServerPlayer player) {
		return STREAKS.getOrDefault(player.getUUID(), 0);
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(PlayPayload.TYPE, (payload, context) -> handlePlay(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(DoublePayload.TYPE, (payload, context) -> handleDouble(context.player(), payload));
	}

	private static boolean busy(ServerPlayer player) {
		Long until = BUSY_UNTIL.get(player.getUUID());
		return until != null && System.currentTimeMillis() < until;
	}

	private static void error(ServerPlayer player, String message) {
		ServerPlayNetworking.send(player, ResultPayload.error(message));
	}

	// ---------- обычное кручение ----------
	private static void handlePlay(ServerPlayer player, PlayPayload payload) {
		if (busy(player)) {
			return;
		}
		Inventory inv = player.getInventory();
		int slot = payload.betSlot();
		if (slot < 0 || slot >= 36) {
			error(player, "Ставка изменилась, выбери заново");
			return;
		}
		ItemStack stack = inv.getItem(slot);
		int betAmount = payload.betAmount();
		if (stack.isEmpty() || stack.is(CasinoMod.CHIP) || betAmount < 1 || betAmount > stack.getCount()) {
			error(player, "Ставка изменилась, выбери заново");
			return;
		}
		Item prize = CasinoLogic.itemById(payload.prizeId());
		int prizeAmount = payload.prizeAmount();
		if (prize == null || prize == Items.AIR || prize == CasinoMod.CHIP || prizeAmount < 1 || prizeAmount > CasinoLogic.MAX_PRIZE) {
			error(player, "Такой приз казино выдать не может");
			return;
		}

		Item betItem = stack.getItem();
		long betValue = (long) CasinoLogic.value(betItem) * betAmount;
		long prizeValue = (long) CasinoLogic.value(prize) * prizeAmount;
		int prevStreak = streakOf(player);
		double chance = CasinoLogic.totalChance(betValue, prizeValue, prevStreak);
		boolean won = ThreadLocalRandom.current().nextDouble() < chance;

		// ставка сразу уходит из инвентаря, исход уже решён
		if (stack.getCount() == betAmount) {
			inv.setItem(slot, ItemStack.EMPTY);
		} else {
			stack.shrink(betAmount);
		}
		if (won) {
			give(player, prize, prizeAmount);
		}
		int streak = won ? prevStreak + 1 : 0;
		STREAKS.put(player.getUUID(), streak);
		BUSY_UNTIL.put(player.getUUID(), System.currentTimeMillis() + ANIM_MS);

		int[] spin = spin(won, chance);
		ServerPlayNetworking.send(player, new ResultPayload("", won, false, spin[0], spin[1],
				CasinoLogic.idOf(betItem), betAmount, CasinoLogic.idOf(prize), prizeAmount,
				streak, prevStreak, (int) Math.round(chance * 1000)));

		if (won && prizeValue >= BROADCAST_VALUE) {
			announce(player, prize, prizeAmount, false);
		}
	}

	// ---------- «удвоить или ничего» ----------
	private static void handleDouble(ServerPlayer player, DoublePayload payload) {
		if (busy(player)) {
			return;
		}
		Item item = CasinoLogic.itemById(payload.itemId());
		int amount = payload.amount();
		if (item == null || item == CasinoMod.CHIP || amount < 1 || amount * 2 > CasinoLogic.MAX_PRIZE) {
			error(player, "Удваивать нечего");
			return;
		}
		if (count(player, item) < amount) {
			error(player, "Приза нет в инвентаре!");
			return;
		}
		remove(player, item, amount);
		boolean won = ThreadLocalRandom.current().nextDouble() < CasinoLogic.DOUBLE_CHANCE;
		if (won) {
			give(player, item, amount * 2);
		}
		BUSY_UNTIL.put(player.getUUID(), System.currentTimeMillis() + ANIM_MS);

		int[] spin = spin(won, CasinoLogic.DOUBLE_CHANCE);
		int streak = streakOf(player);
		String id = CasinoLogic.idOf(item);
		ServerPlayNetworking.send(player, new ResultPayload("", won, true, spin[0], spin[1],
				id, amount, id, amount * 2, streak, streak, (int) Math.round(CasinoLogic.DOUBLE_CHANCE * 1000)));

		if (won && (long) CasinoLogic.value(item) * amount * 2 >= BROADCAST_VALUE) {
			announce(player, item, amount * 2, true);
		}
	}

	private static void announce(ServerPlayer player, Item item, int amount, boolean doubled) {
		try {
			String text = player.getName().getString() + (doubled ? " удвоил и вынес из казино: " : " вынес из казино: ")
					+ new ItemStack(item).getHoverName().getString() + " x" + amount + "!";
			player.level().getServer().getPlayerList().broadcastSystemMessage(Component.literal(text), false);
		} catch (RuntimeException ignored) {
			// объявление не критично
		}
	}

	/** Где будет зелёная зона и где остановится бегунок. Возвращает {ширина зоны, делений до остановки}. */
	private static int[] spin(boolean won, double chance) {
		int slots = CasinoLogic.SLOTS;
		int zone = Math.max(1, Math.min(slots - 2, (int) Math.round(chance * slots)));
		int start = (slots - zone) / 2;
		ThreadLocalRandom rnd = ThreadLocalRandom.current();
		int pos;
		if (won) {
			pos = start + rnd.nextInt(zone);
		} else {
			List<Integer> outside = new ArrayList<>();
			List<Integer> near = new ArrayList<>();
			for (int i = 0; i < slots; i++) {
				if (i < start || i >= start + zone) {
					outside.add(i);
					if ((i >= start - 4 && i < start) || (i >= start + zone && i < start + zone + 4)) {
						near.add(i);
					}
				}
			}
			// почти-промах для драмы
			List<Integer> from = (rnd.nextDouble() < 0.6 && !near.isEmpty()) ? near : outside;
			pos = from.get(rnd.nextInt(from.size()));
		}
		return new int[] {zone, pos};
	}

	// ---------- инвентарь ----------
	private static void give(ServerPlayer player, Item item, int count) {
		int left = count;
		while (left > 0) {
			int max = Math.max(1, new ItemStack(item, 1).getMaxStackSize());
			int n = Math.min(left, max);
			ItemStack stack = new ItemStack(item, n);
			player.getInventory().add(stack);
			if (!stack.isEmpty()) {
				player.drop(stack, false);
			}
			left -= n;
		}
	}

	private static int count(ServerPlayer player, Item item) {
		Inventory inv = player.getInventory();
		int total = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.is(item)) {
				total += s.getCount();
			}
		}
		return total;
	}

	private static void remove(ServerPlayer player, Item item, int amount) {
		Inventory inv = player.getInventory();
		int left = amount;
		for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(item)) {
				continue;
			}
			int take = Math.min(left, s.getCount());
			if (take == s.getCount()) {
				inv.setItem(i, ItemStack.EMPTY);
			} else {
				s.shrink(take);
			}
			left -= take;
		}
	}
}
