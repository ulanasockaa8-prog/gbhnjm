package dev.casino.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Кликабельная область экрана: сама рисуется через painter, а наведение даёт isHovered(). */
final class Zone extends AbstractWidget {
	interface Painter {
		void paint(GuiGraphicsExtractor graphics, Zone zone);
	}

	/** В каких состояниях экрана (битовая маска) область видна. */
	final int states;
	final Painter painter;
	final Runnable click;

	Zone(int x, int y, int width, int height, int states, Painter painter, Runnable click) {
		super(x, y, width, height, Component.empty());
		this.states = states;
		this.painter = painter;
		this.click = click;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
		this.painter.paint(graphics, this);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
