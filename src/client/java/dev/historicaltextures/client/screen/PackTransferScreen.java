package dev.historicaltextures.client.screen;

import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.config.PresetStore;
import dev.historicaltextures.pack.PresetPackExporter;
import dev.historicaltextures.pack.PresetPackImporter;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class PackTransferScreen extends Screen {
	private final PresetsScreen parent;
	private final Work work;
	private boolean started;
	private boolean busy = true;
	private String message = "Please wait…";
	private String heading;

	private PackTransferScreen(PresetsScreen parent, String heading, Work work) {
		super(Component.literal(heading));
		this.parent = parent;
		this.heading = heading;
		this.work = work;
	}

	static Path resourcePacks() {
		return FabricLoader.getInstance().getGameDir().resolve("resourcepacks").toAbsolutePath().normalize();
	}

	static PackTransferScreen export(PresetsScreen parent, Preset selected) {
		return new PackTransferScreen(parent, "Exporting pack", () -> {
			var result = PresetPackExporter.export(selected, resourcePacks());
			return new Outcome("Export complete", "Exported ‘" + result.file().getFileName() + "’ to resourcepacks. Wrote "
					+ count(result.texturesWritten(), "texture") + ". Skipped " + count(result.skipped(), "texture") + ".", null);
		});
	}

	static PackTransferScreen importing(PresetsScreen parent, Path input, HistoricalCatalog catalog, PresetStore store) {
		return new PackTransferScreen(parent, "Importing pack", () -> {
			ImportPackScreen.validate(input);
			var result = PresetPackImporter.read(input, catalog);
			String name = input.getFileName().toString();
			if (java.nio.file.Files.isRegularFile(input)) name = name.substring(0, name.length() - 4);
			var saved = store.createImported(name, result);
			String text = saved.map(preset -> "Added " + count(preset.textureChoices().size(), "texture") + " to ‘" + preset.name() + "’.")
					.orElse("No matching textures. No preset created.");
			return new Outcome(saved.isPresent() ? "Import complete" : "No matching textures", text + " Skipped "
					+ count(result.skipped(), "unsupported texture") + ".", saved.orElse(null));
		});
	}

	private static String count(int value, String noun) {
		return value + " " + noun + (value == 1 ? "" : "s");
	}

	@Override
	protected void init() {
		addRenderableWidget(GeneralSettingsScreen.button(this));
		if (!busy) addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 50, height - 34, 100, 20).build());
		if (started) return;
		started = true;
		CompletableFuture.supplyAsync(() -> {
			try { return work.run(); }
			catch (Exception exception) {
				boolean importing = heading.equals("Importing pack");
				return new Outcome("Transfer failed", importing
						? "Could not import pack. It may be unreadable, unsafe or damaged. No preset created."
						: "Could not export pack. Check that resourcepacks is writable and the selected textures are available.", null);
			}
		}).thenAccept(result -> minecraft.execute(() -> {
			busy = false;
			heading = result.heading();
			message = result.message();
			if (result.saved() != null) parent.selectSaved(result.saved().name());
			if (minecraft.gui.screen() == this) rebuildWidgets();
		}));
	}

	@Override
	public Component getTitle() {
		return Component.literal(heading);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return !busy;
	}

	@Override
	public void onClose() {
		if (!busy) minecraft.setScreenAndShow(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, getTitle(), width / 2, 24, 0xFFFFFFFF);
		int y = 56;
		for (var line : font.split(Component.literal(message), width - 40)) {
			graphics.text(font, line, 20, y, 0xFFFFFFFF);
			y += 12;
		}
	}

	private interface Work { Outcome run() throws Exception; }
	private record Outcome(String heading, String message, Preset saved) {}
}
