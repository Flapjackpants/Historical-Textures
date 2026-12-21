package dev.historicaltextures.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.config.PresetStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class ImportPackScreen extends Screen {
	private final PresetsScreen parent;
	private final HistoricalCatalog catalog;
	private final PresetStore store;
	private List<Path> packs = List.of();
	private Path selected;
	private PackList list;
	private Button importButton;
	private boolean started;
	private String hint = "Loading resourcepacks…";

	ImportPackScreen(PresetsScreen parent, HistoricalCatalog catalog, PresetStore store) {
		super(Component.literal("Import pack"));
		this.parent = parent;
		this.catalog = catalog;
		this.store = store;
	}

	static void validate(Path input) throws IOException {
		Path root = PackTransferScreen.resourcePacks();
		if (!input.toAbsolutePath().normalize().getParent().equals(root)) throw new IOException("Pack must be directly inside resourcepacks");
		for (Path path = input; path != null; path = path.getParent()) {
			if (Files.isSymbolicLink(path)) throw new IOException("Symbolic links are unsupported");
		}
		String name = input.getFileName().toString().toLowerCase(Locale.ROOT);
		if (name.startsWith(".") || name.endsWith(".tmp")) throw new IOException("Temporary pack");
		if (Files.isRegularFile(input, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".zip")) return;
		if (Files.isDirectory(input, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(input.resolve("assets"))
				&& Files.isDirectory(input.resolve("assets"), LinkOption.NOFOLLOW_LINKS)) return;
		throw new IOException("Not a ZIP or resource-pack folder");
	}

	@Override
	protected void init() {
		addRenderableWidget(GeneralSettingsScreen.button(this));
		list = addRenderableWidget(new PackList());
		for (Path pack : packs) {
			var entry = new PackEntry(pack);
			list.addPack(entry);
			if (pack.equals(selected)) list.setSelected(entry);
		}
		importButton = addRenderableWidget(Button.builder(Component.literal("Import"), b -> submit()).bounds(width / 2 - 104, height - 30, 100, 20).build());
		importButton.active = selected != null;
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(width / 2 + 4, height - 30, 100, 20).build());
		if (started) return;
		started = true;
		CompletableFuture.supplyAsync(() -> {
			Path root = PackTransferScreen.resourcePacks();
			try {
				for (Path path = root; path != null; path = path.getParent()) if (Files.isSymbolicLink(path)) throw new IOException("Unsafe resourcepacks");
				if (!Files.exists(root)) return List.<Path>of();
				try (var paths = Files.list(root)) {
					return paths.filter(path -> { try { validate(path); return true; } catch (IOException exception) { return false; } })
						.sorted(Comparator.comparing((Path path) -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER).thenComparing(Path::toString)).toList();
				}
			} catch (IOException exception) { throw new java.util.concurrent.CompletionException(exception); }
		}).whenComplete((result, error) -> minecraft.execute(() -> {
			packs = error == null ? result : List.of();
			hint = error != null ? "Cannot read resourcepacks. Cancel and check the folder." : packs.isEmpty()
					? "No packs. Place a ZIP or pack folder in resourcepacks." : "Choose a ZIP or folder from resourcepacks.";
			if (minecraft.gui.screen() == this) rebuildWidgets();
		}));
	}

	private void submit() {
		if (selected == null || !importButton.active) return;
		importButton.active = false;
		minecraft.setScreenAndShow(PackTransferScreen.importing(parent, selected, catalog, store));
	}

	@Override
	public void onClose() { minecraft.setScreenAndShow(parent); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
		int y = 30;
		for (var line : font.split(Component.literal(hint), width - 24)) {
			graphics.text(font, line, 12, y, 0xFFCCCCCC);
			y += 10;
		}
	}

	private final class PackList extends ColumnList<PackEntry> {
		PackList() { super(ImportPackScreen.this.minecraft, ImportPackScreen.this.width - 16, ImportPackScreen.this.height - 106, 64, 26); setX(8); }
		void addPack(PackEntry entry) { addEntry(entry); }
		@Override
		public void setSelected(PackEntry entry) {
			super.setSelected(entry);
			selected = entry == null ? null : entry.path;
			if (importButton != null) importButton.active = selected != null;
		}
		@Override
		public boolean keyPressed(KeyEvent event) {
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) { submit(); return true; }
			return super.keyPressed(event);
		}
	}

	private final class PackEntry extends ObjectSelectionList.Entry<PackEntry> {
		private final Path path;
		PackEntry(Path path) { this.path = path; }
		@Override
		public Component getNarration() { return Component.literal(path.getFileName().toString()); }
		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			if (list.getSelected() == this) graphics.fill(getContentX(), getContentY(), getContentRight(), getContentBottom(), 0x55335588);
			graphics.text(font, ColumnList.fit(font, path.getFileName().toString(), getContentWidth() - 8), getContentX() + 4, getContentY() + 8, 0xFFFFFFFF);
		}
		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
			list.setSelected(this);
			return true;
		}
	}
}
