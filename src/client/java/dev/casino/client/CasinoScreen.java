package dev.casino.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.casino.CasinoLogic;
import dev.casino.CasinoMod;
import dev.casino.net.DoublePayload;
import dev.casino.net.PlayPayload;
import dev.casino.net.ResultPayload;

/** Экран казино: свой интерфейс целиком (инвентарь, поиск приза, бегунок, результат). */
public class CasinoScreen extends Screen {
	private static final int PW = 316;
	private static final int PH = 250;
	private static final int HUB = 1;
	private static final int SPIN = 2;
	private static final int RES = 4;
	private static final int ALL = HUB | SPIN | RES;

	private static final int SLOTW = 6; // ширина деления на полосе бегунка
	private static final int BAR_W = CasinoLogic.SLOTS * SLOTW;
	private static final double RUN = 0.28; // секунд на один проход туда или обратно
	private static final int RUNS = 5;
	private static final double FIN = 1.6; // секунд на торможение
	private static final double REVEAL_AT = RUN * RUNS + FIN;
	private static final double SPIN_END = 4.8;

	private static final int[] CONFETTI = {0xFFFFD84A, 0xFFFF5C5C, 0xFF5CFF9A, 0xFF5CC8FF, 0xFFFF7BE0, 0xFFFFFFFF};

	private final Random rnd = new Random();
	private final List<Zone> zones = new ArrayList<>();
	private final ItemStack chipStack;

	private int px;
	private int py;
	private int state = HUB;
	private int streak;

	// ставка
	private int betSlot = -1;
	private int betAmount = 0;
	// приз
	private Catalog.Entry prize;
	private int prizeAmount = 1;
	// поиск
	private String query = "";
	private final List<Catalog.Entry> filtered = new ArrayList<>();
	private int scrollRow = 0;

	private String note = "";
	private String hint = Jokes.pick(Jokes.IDLE);

	// ожидание ответа сервера и анимация
	private boolean pending;
	private long pendingSince;
	private ResultPayload res;
	private long spinStart;
	private final List<Cue> cues = new ArrayList<>();
	private String waitText = Jokes.pick(Jokes.WAIT);
	private String resultTitle = "";
	private String resultQuip = "";

	// эффекты
	private final List<Confetti> confetti = new ArrayList<>();
	private long lastFrame;
	private long celebrateUntil;
	private long lastRing;
	private int ringIndex;

	private Zone doubleZone;

	private static final class Cue {
		final double time;
		final boolean minor;
		final Runnable action;
		boolean done;

		Cue(double time, boolean minor, Runnable action) {
			this.time = time;
			this.minor = minor;
			this.action = action;
		}
	}

	private static final class Confetti {
		double x;
		double y;
		double vx;
		double vy;
		int color;
		int size;
	}

	public CasinoScreen(int streak) {
		super(Component.literal("Казино"));
		this.streak = streak;
		this.chipStack = new ItemStack(CasinoMod.CHIP);
	}

	// ------------------------------------------------------------------ инициализация

	@Override
	protected void init() {
		this.px = (this.width - PW) / 2;
		this.py = (this.height - PH) / 2;
		this.zones.clear();
		buildZones();
		refilter(false);
	}

	/** Окно не ставит игру на паузу, иначе в одиночной игре сервер не успеет ответить. */
	public boolean isPauseScreen() {
		return false;
	}

	private Zone add(int x, int y, int w, int h, int states, Zone.Painter painter, Runnable click) {
		Zone zone = new Zone(x, y, w, h, states, painter, click);
		this.zones.add(zone);
		this.addRenderableWidget(zone);
		return zone;
	}

	private void buildZones() {
		final int x = px;
		final int y = py;

		// закрыть
		add(x + PW - 18, y + 6, 12, 12, ALL, (g, z) -> {
			int c = z.isHovered() ? Draw.RED : Draw.GOLD_L;
			Draw.ctext(g, this.font, "X", z.getX() + 6, z.getY() + 2, c);
		}, this::onClose);

		// --- слоты ставки и приза ---
		add(x + 20, y + 36, 30, 30, HUB, (g, z) -> {
			Draw.bigSlot(g, z.getX(), z.getY(), 30, z.isHovered());
			ItemStack st = betStack();
			if (st.isEmpty()) {
				Draw.ctext(g, this.font, "+", z.getX() + 15, z.getY() + 11, Draw.GOLD);
			} else {
				g.fakeItem(st, z.getX() + 7, z.getY() + 7);
				if (z.isHovered()) {
					g.setTooltipForNextFrame(this.font, st.getHoverName(), z.getX(), z.getY());
				}
			}
		}, () -> {
			betSlot = -1;
			betAmount = 0;
			refreshHint();
		});

		add(x + 108, y + 36, 30, 30, HUB, (g, z) -> {
			Draw.bigSlot(g, z.getX(), z.getY(), 30, z.isHovered());
			if (prize == null) {
				Draw.ctext(g, this.font, "+", z.getX() + 15, z.getY() + 11, Draw.GOLD);
			} else {
				g.fakeItem(prize.stack(), z.getX() + 7, z.getY() + 7);
				if (z.isHovered()) {
					g.setTooltipForNextFrame(this.font, prize.stack().getHoverName(), z.getX(), z.getY());
				}
			}
		}, () -> {
			prize = null;
			prizeAmount = 1;
			refreshHint();
		});

		// --- количество ставки ---
		small(x + 8, y + 80, 14, "-", () -> changeBet(-1));
		small(x + 24, y + 80, 14, "+", () -> changeBet(1));
		small(x + 40, y + 80, 14, "½", () -> {
			ItemStack st = betStack();
			if (!st.isEmpty()) {
				betAmount = Math.max(1, st.getCount() / 2);
			}
		});
		small(x + 56, y + 80, 26, "ВСЕ", () -> {
			ItemStack st = betStack();
			if (!st.isEmpty()) {
				betAmount = st.getCount();
			}
		});

		// --- количество приза ---
		small(x + 96, y + 80, 24, "-10", () -> changePrize(-10));
		small(x + 122, y + 80, 14, "-", () -> changePrize(-1));
		small(x + 138, y + 80, 14, "+", () -> changePrize(1));
		small(x + 154, y + 80, 24, "+10", () -> changePrize(10));

		// --- кнопка «Крутить» ---
		add(x + 28, y + 138, 130, 20, HUB, (g, z) -> Draw.button(g, this.font, z, "КРУТИТЬ", true, ready(), System.currentTimeMillis()), this::play);

		// --- инвентарь 9x4 (сначала основной, потом хотбар) ---
		for (int cell = 0; cell < 36; cell++) {
			final int slot = slotOf(cell);
			int col = cell % 9;
			int row = cell / 9;
			int cx = x + 8 + col * 18;
			int cy = y + 172 + row * 18 + (row == 3 ? 4 : 0);
			add(cx, cy, 18, 18, HUB, (g, z) -> {
				ItemStack st = invStack(slot);
				Draw.slot(g, z.getX(), z.getY(), 18, z.isHovered(), slot == betSlot && !st.isEmpty());
				if (!st.isEmpty()) {
					g.fakeItem(st, z.getX() + 1, z.getY() + 1);
					g.itemDecorations(this.font, st, z.getX() + 1, z.getY() + 1, null);
					if (z.isHovered()) {
						g.setTooltipForNextFrame(this.font, st.getHoverName(), z.getX(), z.getY());
					}
				}
			}, () -> pickBet(slot));
		}

		// --- поиск приза ---
		add(x + 190, y + 36, 120, 14, HUB, (g, z) -> {
			Draw.well(g, z.getX(), z.getY(), z.getWidth(), z.getHeight());
			String shown = query;
			while (shown.length() > 1 && this.font.width(shown) > z.getWidth() - 12) {
				shown = shown.substring(1);
			}
			if (query.isEmpty()) {
				Draw.text(g, this.font, "Поиск предметов...", z.getX() + 4, z.getY() + 3, 0xFF6F8A78);
			} else {
				Draw.text(g, this.font, shown, z.getX() + 4, z.getY() + 3, Draw.WHITE);
			}
			if ((System.currentTimeMillis() / 500) % 2 == 0) {
				int cx = z.getX() + 4 + this.font.width(shown);
				Draw.rect(g, cx, z.getY() + 2, 1, 10, Draw.GOLD_L);
			}
		}, () -> {
		});

		// --- результаты поиска 5x4 ---
		for (int i = 0; i < 20; i++) {
			final int cellIndex = i;
			int cx = x + 190 + (i % 5) * 24;
			int cy = y + 56 + (i / 5) * 24;
			add(cx, cy, 24, 24, HUB, (g, z) -> {
				Catalog.Entry e = entryAt(cellIndex);
				if (e == null) {
					Draw.rect(g, z.getX() + 1, z.getY() + 1, 22, 22, 0xFF0A2A1C);
					return;
				}
				Draw.slot(g, z.getX(), z.getY(), 24, z.isHovered(), e == prize);
				g.fakeItem(e.stack(), z.getX() + 4, z.getY() + 4);
				if (z.isHovered()) {
					g.setTooltipForNextFrame(this.font, e.stack().getHoverName(), z.getX(), z.getY());
				}
			}, () -> {
				Catalog.Entry e = entryAt(cellIndex);
				if (e != null) {
					prize = e;
					prizeAmount = 1;
					refreshHint();
				}
			});
		}
		small(x + 190, y + 156, 18, "<", () -> scrollRow = Math.max(0, scrollRow - 4));
		small(x + 210, y + 156, 18, ">", () -> scrollRow = Math.min(maxScroll(), scrollRow + 4));

		// --- окно ожидания / бегунка ---
		final int sx = px + 18;
		final int sy = py + 50;
		add(sx + 280 / 2 - 45, sy + 150 - 24, 90, 16, SPIN, (g, z) -> Draw.button(g, this.font, z, "Пропустить", res != null, false, 0L), () -> {
			if (res != null) {
				skipSpin();
			}
		});

		// --- окно результата ---
		final int rx = px + 18;
		final int ry = py + 30;
		doubleZone = add(rx + 140 - 60, ry + 190 - 66, 120, 20, RES,
				(g, z) -> Draw.button(g, this.font, z, "x2 или всё!", true, true, System.currentTimeMillis()), this::doubleOrNothing);
		add(rx + 24, ry + 190 - 36, 110, 20, RES, (g, z) -> Draw.button(g, this.font, z, "Ещё раз", true, false, 0L), this::again);
		add(rx + 280 - 134, ry + 190 - 36, 110, 20, RES, (g, z) -> Draw.button(g, this.font, z, "Свалить", true, false, 0L), this::onClose);
	}

	private void small(int x, int y, int w, String label, Runnable action) {
		add(x, y, w, 12, HUB, (g, z) -> Draw.button(g, this.font, z, label, true, false, 0L), action);
	}

	// ------------------------------------------------------------------ данные

	private static int slotOf(int cell) {
		return cell < 27 ? 9 + cell : cell - 27;
	}

	private ItemStack invStack(int slot) {
		if (this.minecraft == null || this.minecraft.player == null) {
			return ItemStack.EMPTY;
		}
		Inventory inv = this.minecraft.player.getInventory();
		return inv.getItem(slot);
	}

	private ItemStack betStack() {
		return betSlot < 0 ? ItemStack.EMPTY : invStack(betSlot);
	}

	private boolean ready() {
		return prize != null && !betStack().isEmpty();
	}

	private long betValue() {
		ItemStack st = betStack();
		return st.isEmpty() ? 0 : (long) CasinoLogic.value(st.getItem()) * betAmount;
	}

	private long prizeValue() {
		return prize == null ? 0 : (long) prize.value() * prizeAmount;
	}

	private double chanceNow() {
		return CasinoLogic.totalChance(betValue(), prizeValue(), streak);
	}

	private void validateBet() {
		if (betSlot < 0) {
			return;
		}
		ItemStack st = invStack(betSlot);
		if (st.isEmpty() || st.is(CasinoMod.CHIP)) {
			betSlot = -1;
			betAmount = 0;
			return;
		}
		betAmount = Math.max(1, Math.min(betAmount, st.getCount()));
	}

	private void pickBet(int slot) {
		ItemStack st = invStack(slot);
		if (st.isEmpty() || st.is(CasinoMod.CHIP)) {
			return;
		}
		betSlot = slot;
		betAmount = st.getCount();
		note = "";
		refreshHint();
	}

	private void changeBet(int delta) {
		ItemStack st = betStack();
		if (!st.isEmpty()) {
			betAmount = Math.max(1, Math.min(st.getCount(), betAmount + delta));
		}
	}

	private void changePrize(int delta) {
		if (prize != null) {
			prizeAmount = Math.max(1, Math.min(CasinoLogic.MAX_PRIZE, prizeAmount + delta));
		}
	}

	private void refreshHint() {
		if (ready()) {
			double c = chanceNow();
			hint = Jokes.pick(c < 0.2 ? Jokes.LOW : (c < 0.65 ? Jokes.MID : Jokes.HIGH));
		} else {
			hint = Jokes.pick(Jokes.IDLE);
		}
	}

	private void refilter(boolean resetScroll) {
		String q = Catalog.norm(query.trim());
		String qid = q.replace(' ', '_');
		filtered.clear();
		for (Catalog.Entry e : Catalog.all()) {
			if (q.isEmpty() || e.lname().contains(q) || e.id().contains(qid)) {
				filtered.add(e);
			}
		}
		if (resetScroll) {
			scrollRow = 0;
		}
		scrollRow = Math.min(scrollRow, maxScroll());
	}

	private int maxScroll() {
		int rows = (filtered.size() + 4) / 5;
		return Math.max(0, rows - 4);
	}

	private Catalog.Entry entryAt(int cellIndex) {
		int idx = scrollRow * 5 + cellIndex;
		return idx < filtered.size() ? filtered.get(idx) : null;
	}

	// ------------------------------------------------------------------ действия

	private void play() {
		if (pending) {
			return;
		}
		if (!ready()) {
			note = Jokes.pick(Jokes.NOT_READY);
			return;
		}
		ClientPlayNetworking.send(new PlayPayload(betSlot, betAmount, prize.id(), prizeAmount));
		startWaiting();
	}

	private void doubleOrNothing() {
		if (pending || res == null || !canDouble()) {
			return;
		}
		ClientPlayNetworking.send(new DoublePayload(res.prizeId(), res.prizeAmount()));
		startWaiting();
	}

	private boolean canDouble() {
		return res != null && res.won() && res.prizeAmount() * 2 <= CasinoLogic.MAX_PRIZE;
	}

	private void again() {
		state = HUB;
		betSlot = -1;
		betAmount = 0;
		res = null;
		note = "";
		confetti.clear();
		refreshHint();
	}

	private void startWaiting() {
		pending = true;
		pendingSince = System.currentTimeMillis();
		res = null;
		state = SPIN;
		cues.clear();
		confetti.clear();
		celebrateUntil = 0;
		waitText = Jokes.pick(Jokes.WAIT);
	}

	/** Сюда приходит ответ сервера. */
	public void onResult(ResultPayload p) {
		pending = false;
		if (!p.error().isEmpty()) {
			state = HUB;
			note = p.error();
			res = null;
			return;
		}
		res = p;
		streak = p.streak();
		spinStart = System.currentTimeMillis();
		state = SPIN;
		resultTitle = p.won() ? Jokes.pick(Jokes.WIN_TITLE) : Jokes.pick(Jokes.LOSE_TITLE);
		resultQuip = p.won() ? Jokes.pick(Jokes.WIN_QUIP) : Jokes.pick(Jokes.LOSE_QUIP);
		if (p.isDouble()) {
			resultTitle = p.won() ? "УДВОИЛ!" : "ВСЁ УЛЕТЕЛО";
		}
		buildCues(p.won());
	}

	private void buildCues(boolean won) {
		cues.clear();
		// быстрые щелчки, пока бегунок мечется
		for (double t = 0; t < RUN * RUNS; t += 0.14) {
			final float pitch = ((int) (t / 0.14)) % 2 == 0 ? 1.0F : 1.25F;
			cues.add(new Cue(t, true, () -> Sfx.tick(pitch)));
		}
		// замедление
		double[] slow = {0, 0.15, 0.3, 0.5, 0.75, 1.05, 1.4};
		for (int i = 0; i < slow.length; i++) {
			final float pitch = 1.2F - i * 0.07F;
			cues.add(new Cue(RUN * RUNS + slow[i], true, () -> Sfx.tick(pitch)));
		}
		cues.add(new Cue(REVEAL_AT, false, Sfx::bell));
		if (won) {
			float[] notes = {1.0F, 1.26F, 1.5F, 2.0F};
			for (int i = 0; i < notes.length; i++) {
				final float pitch = notes[i];
				cues.add(new Cue(REVEAL_AT + 0.2 + i * 0.15, false, () -> Sfx.pling(pitch)));
			}
			cues.add(new Cue(REVEAL_AT + 0.2, false, () -> {
				Sfx.levelUp();
				startCelebration();
			}));
		} else {
			float[] notes = {0.8F, 0.65F, 0.5F};
			for (int i = 0; i < notes.length; i++) {
				final float pitch = notes[i];
				cues.add(new Cue(REVEAL_AT + 0.2 + i * 0.2, false, () -> Sfx.bass(pitch)));
			}
			cues.add(new Cue(REVEAL_AT + 0.2, false, Sfx::no));
		}
	}

	private void fireCues(double t) {
		for (Cue c : cues) {
			if (!c.done && t >= c.time) {
				c.done = true;
				c.action.run();
			}
		}
	}

	private void skipSpin() {
		for (Cue c : cues) {
			if (!c.done) {
				c.done = true;
				if (!c.minor) {
					c.action.run();
				}
			}
		}
		state = RES;
	}

	private void startCelebration() {
		celebrateUntil = System.currentTimeMillis() + 3000;
		ringIndex = 0;
		lastRing = 0;
		for (int i = 0; i < 140; i++) {
			Confetti c = new Confetti();
			c.x = px + rnd.nextInt(PW);
			c.y = py - 10 - rnd.nextInt(60);
			c.vx = rnd.nextDouble() * 60 - 30;
			c.vy = 30 + rnd.nextDouble() * 90;
			c.color = CONFETTI[rnd.nextInt(CONFETTI.length)];
			c.size = 2 + rnd.nextInt(2);
			confetti.add(c);
		}
	}

	// ------------------------------------------------------------------ ввод

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			for (int i = zones.size() - 1; i >= 0; i--) {
				Zone z = zones.get(i);
				if (z.visible && z.active && z.isHovered()) {
					Sfx.ui();
					z.click.run();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (state == HUB) {
			int dir = scrollY > 0 ? -1 : (scrollY < 0 ? 1 : 0);
			scrollRow = Math.max(0, Math.min(maxScroll(), scrollRow + dir));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (state == HUB) {
			String s = event.codepointAsString();
			if (!s.isEmpty() && !Character.isISOControl(s.codePointAt(0)) && query.length() < 24) {
				query += s;
				refilter(true);
				return true;
			}
		}
		return super.charTyped(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (state == HUB && event.key() == InputConstants.KEY_BACKSPACE) {
			if (!query.isEmpty()) {
				query = query.substring(0, query.length() - 1);
				refilter(true);
			}
			return true;
		}
		return super.keyPressed(event);
	}

	// ------------------------------------------------------------------ отрисовка

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		long now = System.currentTimeMillis();
		double dt = lastFrame == 0 ? 0.016 : Math.min(0.1, (now - lastFrame) / 1000.0);
		lastFrame = now;

		validateBet();
		if (pending && now - pendingSince > 9000) {
			pending = false;
			state = HUB;
			note = "Казино молчит. Попробуй ещё раз";
		}
		for (Zone z : zones) {
			z.visible = (z.states & state) != 0;
		}
		doubleZone.visible = state == RES && canDouble();

		Draw.panel(g, px, py, PW, PH);
		if (state == HUB) {
			drawHub(g, now);
		} else {
			Draw.rect(g, px + 5, py + 5, PW - 10, PH - 10, 0xB0000000);
			if (state == SPIN) {
				drawSpin(g, now);
			} else {
				drawResult(g, now);
			}
		}

		super.extractRenderState(g);
		drawFx(g, now, dt);
	}

	private int twinkle(long now, int phase) {
		return 80 + (int) (175 * (0.5 + 0.5 * Math.sin(now / 350.0 + phase)));
	}

	private void drawHub(GuiGraphicsExtractor g, long now) {
		Font f = this.font;
		int x = px;
		int y = py;

		// шапка
		g.fakeItem(chipStack, x + 9, y + 5);
		Draw.stext(g, f, "КАЗИНО", x + 30, y + 7, Draw.GOLD_L, 1.5f);
		Draw.star(g, x + 112, y + 9, 4, twinkle(now, 0));
		Draw.star(g, x + 124, y + 14, 3, twinkle(now, 2));
		Draw.star(g, x + 136, y + 8, 3, twinkle(now, 4));
		if (streak > 0) {
			int bonus = (int) Math.round(CasinoLogic.streakBonus(streak) * 100);
			Draw.rtext(g, f, "Серия: " + streak + " (+" + bonus + "%)", x + PW - 24, y + 8, Draw.GOLD_L);
		}
		Draw.rect(g, x + 8, y + 22, PW - 16, 1, Draw.GOLD_D);

		// слоты
		Draw.ctext(g, f, "Депаем:", x + 35, y + 26, Draw.MUTED);
		Draw.ctext(g, f, "Выбиваем:", x + 123, y + 26, Draw.MUTED);
		Draw.arrow(g, x + 64, y + 44, now);

		ItemStack bs = betStack();
		String betName = bs.isEmpty() ? "из инвентаря" : bs.getHoverName().getString() + " x" + betAmount;
		Draw.cstext(g, f, Draw.fit(f, betName, 98), x + 35, y + 69, bs.isEmpty() ? 0xFF7C9A86 : Draw.WHITE, 0.85f);
		String prizeName = prize == null ? "поиск справа" : prize.name() + " x" + prizeAmount;
		Draw.cstext(g, f, Draw.fit(f, prizeName, 98), x + 123, y + 69, prize == null ? 0xFF7C9A86 : Draw.WHITE, 0.85f);

		// шанс
		Draw.well(g, x + 8, y + 94, 170, 32);
		Draw.text(g, f, "Шанс на победу:", x + 14, y + 98, Draw.MUTED);
		if (ready()) {
			double base = CasinoLogic.baseChance(betValue(), prizeValue());
			double total = chanceNow();
			String pct = String.format("%.1f%%", total * 100);
			Draw.rtext(g, f, pct, x + 172, y + 98, Draw.GOLD_L);
			int bw = 158;
			Draw.rect(g, x + 14, y + 109, bw, 5, 0xFF3A1010);
			Draw.rect(g, x + 14, y + 109, (int) Math.round(bw * base), 5, 0xFF3FBF6A);
			Draw.rect(g, x + 14 + (int) Math.round(bw * base), y + 109, (int) Math.round(bw * (total - base)), 5, 0xFFB8FFD0);
			Draw.stext(g, f, "очки: " + betValue() + " → " + prizeValue(), x + 14, y + 117, 0xFF9FB8A8, 0.8f);
		} else {
			Draw.rtext(g, f, "??%", x + 172, y + 98, Draw.GOLD_L);
			Draw.rect(g, x + 14, y + 109, 158, 5, 0xFF1A3A2A);
			Draw.stext(g, f, "выбери ставку и приз", x + 14, y + 117, 0xFF7C9A86, 0.8f);
		}

		// подсказка / сообщение
		if (!note.isEmpty()) {
			Draw.stext(g, f, Draw.fit(f, note, 200), x + 10, y + 129, Draw.RED, 0.85f);
		} else {
			Draw.stext(g, f, hint, x + 10, y + 129, 0xFFA9C2B0, 0.85f);
		}

		// инвентарь
		Draw.stext(g, f, "Тыкай, что депнуть:", x + 8, y + 162, 0xFF9BD4AE, 0.85f);

		// правая колонка
		Draw.text(g, f, "Поиск приза:", x + 190, y + 26, Draw.MUTED);
		Draw.rtext(g, f, "найдено: " + filtered.size(), x + 310, y + 26, 0xFF7C9A86);
		int pages = Math.max(1, (maxScroll() + 4) / 4);
		int page = Math.min(pages, scrollRow / 4 + 1);
		Draw.stext(g, f, "стр. " + page + "/" + pages, x + 232, y + 159, 0xFF9FB8A8, 0.85f);

		if (prize != null) {
			Draw.stext(g, f, Draw.fit(f, prize.name(), 130), x + 190, y + 172, Draw.WHITE, 0.9f);
			Draw.stext(g, f, "x" + prizeAmount + ", " + prize.value() + " очк. за шт.", x + 190, y + 183, Draw.GOLD_L, 0.85f);
		} else {
			Draw.stext(g, f, "Приз не выбран", x + 190, y + 172, 0xFF7C9A86, 0.9f);
			Draw.stext(g, f, "печатай название и тыкай", x + 190, y + 183, 0xFF7C9A86, 0.85f);
		}
		String[] rules = {"Дороже приз — ниже шанс.", "Победы подряд: до +15%.", "После победы: х2 или всё,", "шанс удвоения 45%."};
		for (int i = 0; i < rules.length; i++) {
			Draw.stext(g, f, rules[i], x + 190, y + 202 + i * 9, 0xFF8FA898, 0.8f);
		}
	}

	private double cursorX(double t) {
		double target = (res.stop() + 0.5) * SLOTW;
		double runsT = RUN * RUNS;
		if (t < runsT) {
			int k = (int) (t / RUN);
			double fr = (t - k * RUN) / RUN;
			return k % 2 == 0 ? BAR_W * fr : BAR_W * (1 - fr);
		}
		if (t < runsT + FIN) {
			double fr = (t - runsT) / FIN;
			double e = 1 - Math.pow(1 - fr, 3);
			return BAR_W + (target - BAR_W) * e;
		}
		return target;
	}

	private void drawSpin(GuiGraphicsExtractor g, long now) {
		Font f = this.font;
		int wx = px + 18;
		int wy = py + 50;
		int ww = 280;
		int wh = 150;
		Draw.window(g, wx, wy, ww, wh);
		Draw.cstext(g, f, "КРУТИМ БАРАБАН!", wx + ww / 2, wy + 8, Draw.GOLD_L, 1.4f);

		if (res == null) {
			int dots = (int) ((now / 300) % 4);
			Draw.ctext(g, f, "Казино думает" + ".".repeat(dots), wx + ww / 2, wy + 70, Draw.MUTED);
			return;
		}
		double t = (now - spinStart) / 1000.0;
		fireCues(t);

		Draw.ctext(g, f, waitText, wx + ww / 2, wy + 30, Draw.MUTED);
		Draw.ctext(g, f, "Шанс: " + Math.round(res.chancePermille() / 10.0) + "%", wx + ww / 2, wy + 42, Draw.GOLD_L);

		int bx = wx + (ww - BAR_W) / 2;
		int by = wy + 70;
		int bh = 22;
		Draw.rect(g, bx - 3, by - 3, BAR_W + 6, bh + 6, Draw.GOLD_D);
		Draw.rect(g, bx - 2, by - 2, BAR_W + 4, bh + 4, 0xFF050E0A);
		g.fillGradient(bx, by, bx + BAR_W, by + bh, 0xFFEA5A5A, 0xFF7A1420);

		int start = (CasinoLogic.SLOTS - res.zone()) / 2;
		int zx = bx + start * SLOTW;
		int zw = res.zone() * SLOTW;
		Draw.rect(g, zx - 1, by - 1, zw + 2, bh + 2, Draw.GOLD_L);
		g.fillGradient(zx, by, zx + zw, by + bh, 0xFF7CFF98, 0xFF1E8A3C);
		for (int i = 5; i < CasinoLogic.SLOTS; i += 5) {
			Draw.rect(g, bx + i * SLOTW, by, 1, bh, 0x38000000);
		}
		Draw.cstext(g, f, "зона выигрыша", zx + zw / 2, by - 13, Draw.GREEN, 0.85f);

		// бегунок
		int cx = bx + (int) Math.round(cursorX(t));
		Draw.rect(g, cx - 1, by - 7, 3, bh + 14, Draw.GOLD_L);
		Draw.rect(g, cx, by - 7, 1, bh + 14, Draw.WHITE);
		for (int i = 0; i < 4; i++) {
			Draw.rect(g, cx - 3 + i, by - 11 + i, 7 - i * 2, 1, Draw.GOLD);
			Draw.rect(g, cx - 3 + i, by + bh + 10 - i, 7 - i * 2, 1, Draw.GOLD);
		}

		// итог
		if (t >= REVEAL_AT) {
			double a = Math.min(1.0, (t - REVEAL_AT) / 0.3);
			int alpha = (int) (255 * a);
			float pulse = 1.6f + (float) (0.12 * Math.sin(now / 120.0));
			if (res.won()) {
				Draw.cstext(g, f, "ВЫИГРЫШ!", wx + ww / 2, wy + 106, Draw.alpha(0x72F29A, alpha), pulse);
			} else {
				Draw.cstext(g, f, "МИМО...", wx + ww / 2, wy + 106, Draw.alpha(0xFF6E6E, alpha), pulse);
			}
		}
		if (t >= SPIN_END) {
			skipSpin();
		}
	}

	private void drawResult(GuiGraphicsExtractor g, long now) {
		Font f = this.font;
		int wx = px + 18;
		int wy = py + 30;
		int ww = 280;
		int wh = 190;
		Draw.window(g, wx, wy, ww, wh);
		if (res == null) {
			return;
		}
		boolean won = res.won();
		int cx = wx + ww / 2;
		String title = (won ? "* " : "x ") + resultTitle + (won ? " *" : " x");
		Draw.cstext(g, f, title, cx, wy + 10, won ? Draw.GOLD_L : Draw.RED, 1.8f);
		Draw.star(g, cx - 70, wy + 40, 4, twinkle(now, 0));
		Draw.star(g, cx + 70, wy + 40, 4, twinkle(now, 3));
		Draw.star(g, cx - 40, wy + 70, 3, twinkle(now, 5));
		Draw.star(g, cx + 40, wy + 70, 3, twinkle(now, 7));

		Item shown = CasinoLogic.itemById(won ? res.prizeId() : res.betId());
		if (shown != null) {
			Draw.bigSlot(g, cx - 20, wy + 34, 40, false);
			g.pose().pushMatrix();
			g.pose().translate((float) (cx - 16), (float) (wy + 38));
			g.pose().scale(2.0f);
			g.fakeItem(new ItemStack(shown), 0, 0);
			g.pose().popMatrix();
		}
		String label = won ? "получено" : "потеряно";
		Draw.cstext(g, f, label, cx, wy + 78, won ? Draw.GREEN : Draw.RED, 0.9f);

		int amount = won ? res.prizeAmount() : res.betAmount();
		String name = shown == null ? "?" : new ItemStack(shown).getHoverName().getString();
		Draw.well(g, wx + 14, wy + 90, ww - 28, 40);
		Draw.cstext(g, f, won ? "Казино в шоке! Ты вынес:" : "Ставка улетела:", cx, wy + 94, won ? Draw.GREEN : Draw.RED, 0.9f);
		Draw.cstext(g, f, Draw.fit(f, name, 200) + " x" + amount, cx, wy + 104, Draw.WHITE, 1.0f);
		Draw.cstext(g, f, resultQuip, cx, wy + 116, 0xFF9FB8A8, 0.85f);

		String extra;
		if (won) {
			extra = res.isDouble() ? "Ещё раз удвоить: шанс 45%" : "Серия побед: " + res.streak() + "   Удвоить: шанс 45%";
		} else {
			extra = (!res.isDouble() && res.prevStreak() > 0) ? "Серия побед сгорела" : "";
		}
		if (!extra.isEmpty()) {
			Draw.cstext(g, f, extra, cx, wy + 136, Draw.GOLD, 0.85f);
		}
	}

	private void drawFx(GuiGraphicsExtractor g, long now, double dt) {
		// конфетти
		for (int i = confetti.size() - 1; i >= 0; i--) {
			Confetti c = confetti.get(i);
			c.x += c.vx * dt;
			c.y += c.vy * dt;
			c.vy += 70 * dt;
			if (c.y > this.height) {
				confetti.remove(i);
				continue;
			}
			Draw.rect(g, (int) c.x, (int) c.y, c.size, c.size, c.color);
		}
		// кольца частиц вокруг игрока (настоящие частицы мира)
		if (now < celebrateUntil && now - lastRing > 140 && this.minecraft != null) {
			lastRing = now;
			LocalPlayer p = this.minecraft.player;
			ClientLevel level = this.minecraft.level;
			if (p != null && level != null) {
				double r = 1.0 + ringIndex * 0.3;
				double yy = p.getY() + 0.4 + ringIndex * 0.35;
				for (int i = 0; i < 16; i++) {
					double a = (i / 16.0) * Math.PI * 2 + ringIndex * 0.4;
					double ex = p.getX() + Math.cos(a) * r;
					double ez = p.getZ() + Math.sin(a) * r;
					if (ringIndex % 3 == 0) {
						level.addParticle(ParticleTypes.FIREWORK, ex, yy, ez, 0.0, 0.08, 0.0);
					} else if (ringIndex % 3 == 1) {
						level.addParticle(ParticleTypes.TOTEM_OF_UNDYING, ex, yy, ez, 0.0, 0.1, 0.0);
					} else {
						level.addParticle(ParticleTypes.END_ROD, ex, yy, ez, 0.0, 0.05, 0.0);
					}
				}
			}
			if (ringIndex == 0) {
				Sfx.launch();
			}
			if (ringIndex == 2) {
				Sfx.blast();
			}
			if (ringIndex == 4) {
				Sfx.twinkle();
			}
			ringIndex++;
		}
	}
}
