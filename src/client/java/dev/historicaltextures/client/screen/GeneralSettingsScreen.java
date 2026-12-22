package dev.historicaltextures.client.screen;

import dev.historicaltextures.client.MusicDevices;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class GeneralSettingsScreen extends Screen {
	private final Screen parent;

	private GeneralSettingsScreen(Screen parent) {
		super(Component.literal("General settings"));
		this.parent = parent;
	}

	static Button button(Screen parent) {
		return button(parent, parent.width - 76, 3, 68);
	}

	static Button button(Screen parent, int x, int y, int width) {
		return Button.builder(Component.literal("Settings…"), b ->
				Minecraft.getInstance().setScreenAndShow(new GeneralSettingsScreen(parent)))
				.bounds(x, y, width, 20).build();
	}

	static String soundtrack() {
		var music = ModConfig.get().music();
		String version = music.version() == null ? "Current" : music.version();
		return music.allowed() == null ? version : version + " (custom)";
	}

	@Override
	protected void init() {
		int x = width / 2 - 100;
		int y = height / 2 - 36;
		addRenderableWidget(Button.builder(Component.literal("Recording…"), b ->
				minecraft.setScreenAndShow(new MusicOutputScreen(this))).bounds(x, y, 200, 20).build());
		var reset = addRenderableWidget(Button.builder(Component.literal("Reset music"), b -> {
			ModConfig.get().setMusic(MusicSelection.VANILLA);
			ModConfig.get().save();
			b.active = false;
		}).bounds(x, y + 52, 200, 20).build());
		reset.active = !ModConfig.get().music().equals(MusicSelection.VANILLA);
		addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
				.bounds(x, height - 30, 200, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 14, 0xFFFFFFFF);
		var output = MusicDevices.output();
		String device = output.separate() ? (output.device().isEmpty() ? "No device selected" : output.device()) : "Game output";
		graphics.centeredText(font, ColumnList.fit(font, "Music output: " + device, width - 16), width / 2, height / 2 - 49, 0xFFCCCCCC);
		graphics.centeredText(font, "Soundtrack: " + soundtrack(), width / 2, height / 2 + 3, 0xFFCCCCCC);
		graphics.centeredText(font, "Restores current music and discs only.", width / 2, height / 2 + 42, 0xFFAAAAAA);
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}
}
