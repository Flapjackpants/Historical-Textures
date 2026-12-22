package dev.historicaltextures.client.screen;

import dev.historicaltextures.client.MusicDevices;
import dev.historicaltextures.client.RecordingDevice;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicOutput;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;

final class MusicOutputScreen extends Screen {
	private final Screen parent;
	private boolean automatic;
	private boolean separate;
	private boolean discs;
	private String device;
	private List<String> outputs;
	private Button test;
	private Button deviceButton;
	private Checkbox separateBox;
	private Button previous;
	private Button next;
	private String status = "";
	private boolean testing;

	MusicOutputScreen(Screen parent) {
		super(Component.literal("Recording and music output"));
		this.parent = parent;
		var settings = ModConfig.get().musicOutput();
		automatic = ModConfig.get().automaticRecording();
		separate = settings.separate();
		discs = settings.includeDiscs();
		device = settings.device();
	}

	@Override
	protected void init() {
		outputs = MusicDevices.names();
		int w = Math.min(320, width - 24);
		int x = (width - w) / 2;
		int y = 30;
		if (RecordingDevice.supported()) {
			addRenderableWidget(Checkbox.builder(Component.literal("Set up automatically with " + RecordingDevice.VIRTUAL), font).pos(x, y)
					.selected(automatic).onValueChange((box, checked) -> {
						automatic = checked;
						status = "";
						refresh();
					}).build());
			y += 20;
		}
		separateBox = addRenderableWidget(Checkbox.builder(Component.literal("Separate music output"), font).pos(x, y)
				.selected(separate).onValueChange((box, checked) -> separate = checked).build());
		addRenderableWidget(Checkbox.builder(Component.literal("Route jukebox discs with music"), font).pos(x, y + 20)
				.selected(discs).onValueChange((box, checked) -> discs = checked).build());
		previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> cycle(-1)).bounds(x, 104, 22, 20).build());
		deviceButton = addRenderableWidget(Button.builder(Component.empty(), b -> cycle(1))
				.bounds(x + 26, 104, w - 52, 20).build());
		next = addRenderableWidget(Button.builder(Component.literal(">"), b -> cycle(1)).bounds(x + w - 22, 104, 22, 20).build());
		test = addRenderableWidget(Button.builder(Component.literal("Test audio"), b -> test()).bounds(x, 128, w / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Refresh devices"), b -> rebuildWidgets())
				.bounds(x + w / 2 + 2, 128, w / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(x, height - 28, w / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
			MusicDevices.apply(new MusicOutput(separate, device, discs), automatic);
			onClose();
		}).bounds(x + w / 2 + 2, height - 28, w / 2 - 2, 20).build());
		refresh();
	}

	private boolean routed() {
		return automatic && RecordingDevice.headphones() != null;
	}

	private String shownDevice() {
		return routed() ? RecordingDevice.headphones() : device;
	}

	private void cycle(int direction) {
		if (outputs.isEmpty()) return;
		int index = outputs.indexOf(device);
		if (index < 0 && direction < 0) index = 0;
		device = outputs.get(Math.floorMod(index + direction, outputs.size()));
		status = "";
		refresh();
	}

	private void refresh() {
		String name = shownDevice().isEmpty() ? "Choose headphones…" : shownDevice();
		deviceButton.setMessage(Component.literal(ColumnList.fit(font, name, deviceButton.getWidth() - 10)));
		deviceButton.setTooltip(Tooltip.create(Component.literal(name)));
		test.active = !testing && outputs.contains(shownDevice());
		separateBox.visible = previous.active = next.active = deviceButton.active = !routed();
	}

	private void test() {
		testing = true;
		status = "Playing a two-note chime…";
		refresh();
		String name = shownDevice();
		MusicDevices.test(name).whenComplete((ignored, error) -> minecraft.execute(() -> {
			testing = false;
			if (name.equals(shownDevice())) status = error == null ? "Check that the recording has no chime." : "Cannot open output. Try another device.";
			refresh();
		}));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		int w = Math.min(320, width - 24);
		int x = (width - w) / 2;
		graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
		graphics.text(font, "Music output device", x, 93, 0xFFFFFFFF);
		boolean missing = !outputs.contains(shownDevice());
		String feedback = status;
		if (missing && separate) feedback = "Music muted until an output is available.";
		else if (status.isEmpty() && automatic) feedback = ModConfig.get().automaticRecording() ? RecordingDevice.status() : "Press Done to set up recording.";
		graphics.text(font, ColumnList.fit(font, feedback, w), x, 152, missing ? 0xFFFFAA55 : 0xFFAAAAAA);
		graphics.textWithWordWrap(font, Component.literal("Record only the game effects device. Capturing the whole desktop or Minecraft app can include music. Use headphones to avoid mic pickup."),
				x, 166, w, 0xFFCCCCCC);
	}

	@Override
	public void onClose() { minecraft.setScreenAndShow(parent); }
}
