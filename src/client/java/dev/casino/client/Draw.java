package dev.casino.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Рисование в стиле «казино-люкс»: изумрудное сукно и золото. Всё нарисовано кодом, без текстур. */
final class Draw {
	static final int GOLD = 0xFFE0B232;
	static final int GOLD_L = 0xFFFFE682;
	static final int GOLD_D = 0xFF785510;
	static final int FELT_TOP = 0xFF105038;
	static final int FELT_BOT = 0xFF082C1D;
	static final int INK = 0xFF04180F;
	static final int WHITE = 0xFFFFFFFF;
	static final int MUTED = 0xFFB4C8B8;
	static final int RED = 0xFFFF6E6E;
	static final int GREEN = 0xFF72F29A;

	private Draw() {
	}

	static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + h, color);
	}

	/** Цвет с заданной прозрачностью (0..255). */
	static int alpha(int rgb, int a) {
		int aa = Math.max(0, Math.min(255, a));
		return (aa << 24) | (rgb & 0x00FFFFFF);
	}

	/** Главная панель: чёрный кант, золотая рамка, сукно. */
	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		rect(g, x, y, w, h, 0xFF050E0A);
		rect(g, x + 1, y + 1, w - 2, h - 2, GOLD_D);
		rect(g, x + 2, y + 2, w - 4, h - 4, GOLD);
		rect(g, x + 3, y + 3, w - 6, h - 6, GOLD_L);
		rect(g, x + 4, y + 4, w - 8, h - 8, GOLD_D);
		g.fillGradient(x + 5, y + 5, x + w - 5, y + h - 5, FELT_TOP, FELT_BOT);
		// золотые уголки
		int[][] corners = {{x + 6, y + 6}, {x + w - 12, y + 6}, {x + 6, y + h - 12}, {x + w - 12, y + h - 12}};
		for (int[] c : corners) {
			rect(g, c[0], c[1], 6, 2, GOLD);
			rect(g, c[0], c[1], 2, 6, GOLD);
			rect(g, c[0] + 4, c[1] + 4, 2, 2, GOLD_L);
		}
	}

	/** Окошко поверх панели (спин, результат). */
	static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		rect(g, x, y, w, h, 0xFF050E0A);
		rect(g, x + 1, y + 1, w - 2, h - 2, GOLD);
		rect(g, x + 2, y + 2, w - 4, h - 4, GOLD_D);
		g.fillGradient(x + 3, y + 3, x + w - 3, y + h - 3, 0xFF0E4630, 0xFF06241A);
	}

	/** Тёмная вдавленная плашка. */
	static void well(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		rect(g, x, y, w, h, GOLD_D);
		rect(g, x + 1, y + 1, w - 2, h - 2, INK);
	}

	/** Обычная ячейка инвентаря (size x size). */
	static void slot(GuiGraphicsExtractor g, int x, int y, int size, boolean hover, boolean selected) {
		int border = selected ? GOLD_L : (hover ? GOLD : 0xFF1F5A40);
		rect(g, x, y, size, size, border);
		rect(g, x + 1, y + 1, size - 2, size - 2, hover ? 0xFF0B3524 : INK);
		if (selected) {
			rect(g, x + 1, y + 1, size - 2, 1, GOLD);
			rect(g, x + 1, y + 1, 1, size - 2, GOLD);
		}
	}

	/** Большой слот ставки/приза. */
	static void bigSlot(GuiGraphicsExtractor g, int x, int y, int size, boolean hover) {
		rect(g, x, y, size, size, hover ? GOLD_L : GOLD);
		rect(g, x + 1, y + 1, size - 2, size - 2, 0xFF050E0A);
		rect(g, x + 2, y + 2, size - 4, size - 4, hover ? 0xFF0B3524 : INK);
	}

	static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
		g.text(f, s, x, y, color, true);
	}

	static void ctext(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int color) {
		g.text(f, s, cx - f.width(s) / 2, y, color, true);
	}

	static void rtext(GuiGraphicsExtractor g, Font f, String s, int rx, int y, int color) {
		g.text(f, s, rx - f.width(s), y, color, true);
	}

	/** Текст с масштабом (левый край). */
	static void stext(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, float scale) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale(scale);
		g.text(f, s, 0, 0, color, true);
		g.pose().popMatrix();
	}

	/** Текст с масштабом по центру. */
	static void cstext(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int color, float scale) {
		int w = Math.round(f.width(s) * scale);
		stext(g, f, s, cx - w / 2, y, color, scale);
	}

	/** Обрезает строку по ширине (в пикселях при масштабе 1). */
	static String fit(Font f, String s, int maxWidth) {
		if (f.width(s) <= maxWidth) {
			return s;
		}
		String t = s;
		while (t.length() > 1 && f.width(t + "..") > maxWidth) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "..";
	}

	/** Золотая кнопка. */
	static void button(GuiGraphicsExtractor g, Font f, Zone z, String label, boolean enabled, boolean pulse, long now) {
		int x = z.getX();
		int y = z.getY();
		int w = z.getWidth();
		int h = z.getHeight();
		boolean hov = z.isHovered() && enabled;
		int top;
		int bot;
		if (!enabled) {
			top = 0xFF77776E;
			bot = 0xFF4A4A44;
		} else if (hov) {
			top = 0xFFFFF4B0;
			bot = 0xFFEDBE40;
		} else {
			top = 0xFFFFE070;
			bot = 0xFFD0A020;
		}
		int edge = 0xFF5A3C05;
		if (enabled && pulse) {
			int a = 140 + (int) (115 * (0.5 + 0.5 * Math.sin(now / 260.0)));
			edge = alpha(0xFFF0B0, a);
			rect(g, x - 1, y - 1, w + 2, h + 2, edge);
			edge = 0xFF5A3C05;
		}
		rect(g, x, y, w, h, edge);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, bot);
		rect(g, x + 1, y + 1, w - 2, 1, enabled ? 0x80FFFFFF : 0x30FFFFFF);
		int color = enabled ? 0xFF2A1400 : 0xFF222220;
		g.text(f, label, x + (w - f.width(label)) / 2, y + (h - 8) / 2 + 1, color, false);
	}

	/** Четырёхлучевая искра. */
	static void star(GuiGraphicsExtractor g, int cx, int cy, int len, int a) {
		int c = alpha(0xFFE680, a);
		int c2 = alpha(0xFFFFFF, a);
		rect(g, cx - len, cy, len * 2 + 1, 1, c);
		rect(g, cx, cy - len, 1, len * 2 + 1, c);
		rect(g, cx - len / 2, cy - len / 2, len + 1, len + 1, alpha(0xFFE680, a / 2));
		rect(g, cx, cy, 1, 1, c2);
	}

	/** Золотая стрелка вправо (w=28, h=14). */
	static void arrow(GuiGraphicsExtractor g, int x, int y, long now) {
		int a = 200 + (int) (55 * Math.sin(now / 300.0));
		int c = alpha(0xE0B232, a);
		rect(g, x, y + 5, 16, 4, c);
		for (int i = 0; i < 7; i++) {
			rect(g, x + 16 + i, y + i, 1, 14 - i * 2, c);
		}
	}
}
