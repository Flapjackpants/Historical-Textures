package dev.historicaltextures.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

final class MusicEraScreen extends Screen {
	private final Screen parent;

	MusicEraScreen(Screen parent) {
		super(Component.literal("Choose music era"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		var list = addRenderableWidget(new ColumnList<Row>(minecraft, width - 16, height - 66, 32, 26) {
			@Override
			public boolean keyPressed(KeyEvent event) {
				if (getSelected() != null && event.key() == InputConstants.KEY_RETURN) {
					getSelected().select();
					return true;
				}
				return super.keyPressed(event);
			}
		});
		list.setX(8);
		List<Row> rows = new ArrayList<>();
		rows.add(new Row("Current", MusicSelection.VANILLA));
		for (String id : BuiltInPresets.MUSIC_MILESTONES.reversed()) {
			var version = HistoricalVersion.parse(id).orElseThrow();
			rows.add(new Row(version.label(), MusicSelection.historical(version)));
		}
		list.replaceEntries(rows);
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
	}

	@Override
	public void onClose() { minecraft.setScreenAndShow(parent); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 7, 0xFFFFFFFF);
		graphics.centeredText(font, Component.literal("Replaces music choices only."), width / 2, 19, 0xFFAAAAAA);
	}

	private final class Row extends ObjectSelectionList.Entry<Row> {
		final String label;
		final MusicSelection selection;
		final String detail;

		Row(String label, MusicSelection selection) {
			this.label = label;
			this.selection = selection;
			this.detail = selection == MusicSelection.VANILLA ? "Use the default soundtrack"
					: selection.paths(MusicLibrary.hasCalm4()).size() + " tracks including discs";
		}

		void select() {
			ModConfig.get().setMusic(selection);
			ModConfig.get().save();
			onClose();
		}

		@Override
		public Component getNarration() { return Component.literal(label + ", " + detail); }

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			if (hovered) graphics.fill(getContentX(), getContentY(), getContentRight(), getContentBottom(), 0x55335588);
			graphics.text(font, label, getContentX() + 5, getContentY() + 2, 0xFFFFFFFF);
			graphics.text(font, detail, getContentX() + 5, getContentY() + 13, 0xFFAAAAAA);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
			select();
			return true;
		}
	}
}
