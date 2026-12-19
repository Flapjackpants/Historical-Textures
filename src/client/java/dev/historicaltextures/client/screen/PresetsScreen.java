package dev.historicaltextures.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.config.PresetStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PresetsScreen extends Screen {
	private static final int TEXT_WHITE = 0xFFFFFFFF;
	private static final int TEXT_MUTED = 0xFFA0A0A0;
	private static final int SELECTED_ROW = 0x55335588;
	private static final int ENTRY_HEIGHT = 26;

	private final Screen parent;
	private HistoricalCatalog catalog;
	private List<HistoricalVersion> versions = List.of();
	private boolean custom;
	private boolean snapshots;
	private boolean matchMusic = ModConfig.get().matchMusic();
	private boolean bedrock;
	private boolean console;
	private int listTop;
	private HistoricalVersion.Era era;
	private String family;
	private String historicalSelection;
	private Preset resolved;
	private HistoricalVersion resolvedVersion;
	private PresetList presetList;
	private PresetContentsList contentsList;
	private Button applyButton;
	private Button overwriteButton;
	private Button deleteButton;
	private Button exportButton;
	private String selectedPresetName;

	public PresetsScreen(Screen parent) {
		super(Component.literal("Presets"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		catalog = HistoricalCatalog.get();
		versions = BuiltInPresets.browserVersions(catalog);
		resolved = null;
		resolvedVersion = null;
		if (era != null && !editionVisible(era)) {
			era = null;
			family = null;
			historicalSelection = null;
		}
		if (family != null && visibleVersions().stream().noneMatch(v -> v.era() == era && v.family().equals(family))) {
			family = null;
			historicalSelection = null;
		}
		boolean leaves = custom || family != null;
		boolean twoRows = width < 640;
		int tabWidth = 80;
		int tabX = 8;
		Button historicalTab = addRenderableWidget(Button.builder(Component.literal("Historical"), b -> switchTab(false))
				.bounds(tabX, 26, tabWidth, 20).build());
		historicalTab.active = custom;
		Button customTab = addRenderableWidget(Button.builder(Component.literal("Custom"), b -> switchTab(true))
				.bounds(tabX + tabWidth + 4, 26, tabWidth, 20).build());
		customTab.active = !custom;
		Button importButton = addRenderableWidget(Button.builder(Component.literal("Import…"), b ->
				minecraft.setScreenAndShow(new ImportPackScreen(this, catalog, PresetStore.get())))
				.bounds(176, 26, 64, 20).build());
		importButton.active = custom;
		exportButton = addRenderableWidget(Button.builder(Component.literal("Export"), b -> {
			Preset selected = selectedPreset();
			if (selected != null && !selected.textureChoices().isEmpty()) {
				minecraft.setScreenAndShow(PackTransferScreen.export(this, selected));
			}
		}).bounds(244, 26, 64, 20).build());
		Button snapshotButton = addRenderableWidget(Button.builder(Component.literal("Snapshots: " + (snapshots ? "ON" : "OFF")), b -> {
			snapshots = !snapshots;
			if (!snapshots && versions.stream().anyMatch(v -> v.label().equals(historicalSelection) && v.snapshot())) {
				historicalSelection = null;
				resolved = null;
				resolvedVersion = null;
			}
			rebuildWidgets();
		}).bounds(width - 108, twoRows ? 50 : 26, 100, 20).build());
		snapshotButton.active = !custom;
		Button bedrockButton = addRenderableWidget(Button.builder(Component.literal("Bedrock: " + (bedrock ? "ON" : "OFF")), b -> {
			bedrock = !bedrock;
			rebuildWidgets();
		}).bounds(width - 304, twoRows ? 50 : 26, 94, 20).build());
		bedrockButton.active = !custom;
		Button consoleButton = addRenderableWidget(Button.builder(Component.literal("Console: " + (console ? "ON" : "OFF")), b -> {
			console = !console;
			rebuildWidgets();
		}).bounds(width - 206, twoRows ? 50 : 26, 94, 20).build());
		consoleButton.active = !custom;

		listTop = twoRows ? 88 : 64;
		if (!custom && leaves) {
			addRenderableWidget(Checkbox.builder(Component.literal("Match music to preset version"), font)
					.pos(8, listTop - 12).selected(matchMusic)
					.tooltip(Tooltip.create(Component.literal("Off keeps your current music. Apply saves this preference.")))
					.onValueChange((box, value) -> {
						matchMusic = value;
						if (selectedPreset() != null) showPreset(selectedPreset());
					}).build());
			listTop += 22;
		}
		int listBottom = height - 40;
		int listHeight = listBottom - listTop;
		int listWidth = leaves ? (width - 24) * 2 / 5 : width - 16;
		presetList = new PresetList(minecraft, listWidth, listHeight, listTop, ENTRY_HEIGHT);
		presetList.setX(8);

		int contentsX = leaves ? 8 + listWidth + 8 : 8;
		int contentsWidth = width - 8 - contentsX;
		contentsList = new PresetContentsList(minecraft, contentsWidth, listHeight, listTop);
		contentsList.setX(contentsX);
		contentsList.setY(listTop);

		addRenderableWidget(presetList);
		if (leaves) addRenderableWidget(contentsList);
		rebuildEntries();

		int[] widths = buttonWidths();
		int buttonY = height - 28;
		int x = 8;
		applyButton = addRenderableWidget(Button.builder(Component.literal("Apply"), b -> applySelected())
				.bounds(x, buttonY, widths[0], 20).build());
		x += widths[0] + 4;
		overwriteButton = addRenderableWidget(Button.builder(Component.literal("Overwrite"), b -> overwriteSelected())
				.bounds(x, buttonY, widths[1], 20).build());
		x += widths[1] + 4;
		deleteButton = addRenderableWidget(Button.builder(Component.literal("Delete"), b -> deleteSelected())
				.bounds(x, buttonY, widths[2], 20).build());
		x += widths[2] + 4;
		addRenderableWidget(Button.builder(Component.literal("Save current…"), b ->
						minecraft.setScreenAndShow(new SavePresetScreen(this)))
				.bounds(x, buttonY, widths[3], 20).build());
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
				.bounds(width - 8 - widths[4], buttonY, widths[4], 20).build());
		updateButtons();
	}

	private void switchTab(boolean custom) {
		this.custom = custom;
		rebuildWidgets();
	}

	void selectSaved(String name) {
		custom = true;
		selectedPresetName = name;
	}

	private int[] buttonWidths() {
		int[] widths = {50, 64, 46, 90, 50};
		String[] labels = {"Apply", "Overwrite", "Delete", "Save current…", "Back"};
		int available = width - 32;
		int total = 0;
		for (int buttonWidth : widths) {
			total += buttonWidth;
		}
		if (total <= available) {
			return widths;
		}
		while (total > available) {
			int largest = 0;
			for (int i = 1; i < widths.length; i++) {
				if (widths[i] - font.width(labels[i]) > widths[largest] - font.width(labels[largest])) {
					largest = i;
				}
			}
			if (widths[largest] <= font.width(labels[largest]) + 8) {
				break;
			}
			widths[largest]--;
			total--;
		}
		return widths;
	}

	private void rebuildEntries() {
		List<PresetList.Entry> entries = new ArrayList<>();
		if (custom) {
			for (Preset preset : PresetStore.get().userPresets()) entries.add(new LeafEntry(preset, null));
		} else if (era == null) {
			for (HistoricalVersion.Era value : HistoricalVersion.Era.values()) {
				if (!editionVisible(value)) continue;
				entries.add(new FolderEntry(eraLabel(value), visibleVersions().stream().filter(v -> v.era() == value).count(), () -> {
					era = value;
					rebuildWidgets();
				}));
			}
		} else if (family == null) {
			for (String value : visibleVersions().stream().filter(v -> v.era() == era).map(HistoricalVersion::family).distinct().toList()) {
				entries.add(new FolderEntry(value, visibleVersions().stream().filter(v -> v.era() == era && v.family().equals(value)).count(), () -> {
					family = value;
					rebuildWidgets();
				}));
			}
		} else {
			for (HistoricalVersion version : visibleVersions()) {
				if (version.era() == era && version.family().equals(family)) entries.add(new LeafEntry(null, version));
			}
		}
		presetList.replaceEntries(entries);
		presetList.setScrollAmount(0);

		LeafEntry selectedEntry = null;
		for (PresetList.Entry entry : entries) {
			if (entry instanceof LeafEntry presetEntry
					&& presetEntry.name().equalsIgnoreCase(custom ? selectedPresetName : historicalSelection)) {
				selectedEntry = presetEntry;
				break;
			}
		}
		if (selectedEntry == null && !entries.isEmpty() && entries.get(0) instanceof LeafEntry leaf) {
			selectedEntry = leaf;
		}
		if (selectedEntry != null) {
			presetList.setSelected(selectedEntry);
		} else {
			contentsList.show(Map.of(), Map.of(), ModConfig.get().hideVillagerHood());
		}
	}

	List<String> builtInNames() {
		return versions.stream().map(HistoricalVersion::label).toList();
	}

	private List<HistoricalVersion> visibleVersions() {
		return versions.stream().filter(v -> editionVisible(v.era())).filter(v -> snapshots || !v.snapshot()).toList();
	}

	private boolean editionVisible(HistoricalVersion.Era value) {
		return value == HistoricalVersion.Era.BEDROCK ? bedrock : value != HistoricalVersion.Era.CONSOLE || console;
	}

	private static String eraLabel(HistoricalVersion.Era era) {
		String name = era.name().toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(name.charAt(0)) + name.substring(1);
	}

	private Preset selectedPreset() {
		if (presetList == null) {
			return null;
		}
		return presetList.getSelected() instanceof LeafEntry entry ? entry.value() : null;
	}

	private void showPreset(Preset preset) {
		contentsList.show(preset.textureChoices(), preset.soundChoices(), preset.hideVillagerHood(),
				preset.builtIn() && !matchMusic ? null : preset.music());
	}

	private void updateButtons() {
		Preset selected = selectedPreset();
		applyButton.active = selected != null;
		overwriteButton.active = selected != null && !selected.builtIn();
		deleteButton.active = selected != null && !selected.builtIn();
		exportButton.active = selected != null && !selected.textureChoices().isEmpty();
	}

	private void applySelected() {
		Preset preset = selectedPreset();
		if (preset == null) {
			return;
		}
		if (ModConfig.get().hasChoices()) {
			minecraft.setScreenAndShow(new ConfirmScreen(yes -> {
				if (yes) {
					applyPreset(preset);
				} else {
					minecraft.setScreenAndShow(this);
				}
			}, Component.literal("Load preset \"" + preset.name() + "\"?"),
					Component.literal("This replaces your current selections.")));
		} else {
			applyPreset(preset);
		}
	}

	private void applyPreset(Preset preset) {
		if (preset.builtIn()) ModConfig.get().setMatchMusic(matchMusic);
		ModConfig.get().applyPreset(preset);
		ModConfig.get().save();
		minecraft.setScreenAndShow(parent);
		HistoricalTexturesConfigScreen.applyAndReport(minecraft);
	}

	private void overwriteSelected() {
		Preset preset = selectedPreset();
		if (preset == null || preset.builtIn()) {
			return;
		}
		minecraft.setScreenAndShow(new ConfirmSavePresetScreen(this, this, preset.name()));
	}

	private void deleteSelected() {
		Preset preset = selectedPreset();
		if (preset == null || preset.builtIn()) {
			return;
		}
		minecraft.setScreenAndShow(new ConfirmScreen(yes -> {
			if (yes) {
				PresetStore.get().delete(preset.name());
			}
			minecraft.setScreenAndShow(this);
		}, Component.literal("Delete preset \"" + preset.name() + "\"?"),
				Component.literal("This removes the saved preset.")));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		updateButtons();
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 12, TEXT_WHITE);
		String path = custom ? "Custom" : "Historical" + (era == null ? "" : " > " + eraLabel(era))
				+ (family == null ? "" : " > " + family);
		graphics.text(font, ColumnList.fit(font, path, width - 16), 8, listTop - 12, TEXT_MUTED);
		if (presetList.children().isEmpty()) {
			String empty = custom ? "No saved presets. Save current…" : "No builds available. Add optional archives.";
			if (!custom && (era == HistoricalVersion.Era.CONSOLE || era == HistoricalVersion.Era.BEDROCK)) {
				empty = era == HistoricalVersion.Era.CONSOLE ? "Add console-tu12.zip or a version folder to" : "Add bedrock-1.2.0.zip or a version folder to";
				graphics.text(font, "config/historical_textures/versions", 12, listTop + 24, TEXT_MUTED);
			}
			graphics.text(font, ColumnList.fit(font, empty, presetList.getWidth() - 16), 12, listTop + 10, TEXT_MUTED);
		}
		graphics.centeredText(font,
				Component.literal(ColumnList.fit(font, family == null && !custom ? "Open a folder to browse builds." : "Apply loads selections and reloads resources.", width - 16)),
				width / 2, height - 38, TEXT_MUTED);
	}

	@Override
	public void onClose() {
		if (!custom && family != null) {
			family = null;
			rebuildWidgets();
		} else if (!custom && era != null) {
			era = null;
			rebuildWidgets();
		} else {
			minecraft.setScreenAndShow(parent);
		}
	}

	private final class LeafEntry extends PresetList.Entry {
		private final Preset preset;
		private final HistoricalVersion version;

		private LeafEntry(Preset preset, HistoricalVersion version) {
			this.preset = preset;
			this.version = version;
		}

		private String name() {
			return version == null ? preset.name() : version.label();
		}

		private Preset value() {
			if (version == null) return preset;
			if (!version.equals(resolvedVersion)) {
				resolved = BuiltInPresets.resolve(catalog, version);
				resolvedVersion = version;
			}
			return resolved;
		}

		@Override
		public Component getNarration() {
			return Component.literal(name());
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			if (presetList.getSelected() == this) {
				graphics.fill(getContentX(), getContentY(), getContentRight(), getContentBottom(), SELECTED_ROW);
			}
			int maxW = getContentRight() - (getContentX() + 4) - 4;
			String subtitle = version == null ? "Saved preset" : catalog.releaseChoices().containsKey(version.id())
					? "Archive + estimates" : BuiltInPresets.MUSIC_MILESTONES.contains(version.id()) ? "Music + estimates" : "Dated estimates";
			graphics.text(font, ColumnList.fit(font, name(), maxW), getContentX() + 4, getContentY() + 3, TEXT_WHITE);
			graphics.text(font, ColumnList.fit(font, subtitle, maxW), getContentX() + 4, getContentY() + 15, TEXT_MUTED);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
				return false;
			}
			presetList.setSelected(this);
			if (doubleClick) {
				applySelected();
			}
			return true;
		}
	}

	private final class FolderEntry extends PresetList.Entry {
		private final String label;
		private final long count;
		private final Runnable open;

		private FolderEntry(String label, long count, Runnable open) {
			this.label = label;
			this.count = count;
			this.open = open;
		}

		@Override
		public Component getNarration() {
			return Component.literal(label + ", folder, " + count + " builds");
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			int x = getContentX() + 5;
			int y = getContentY() + 7;
			graphics.fill(x, y - 2, x + 6, y, 0xFFE0B550);
			graphics.fill(x, y, x + 12, y + 9, 0xFFC69B38);
			graphics.text(font, ColumnList.fit(font, label, getContentWidth() - 44), x + 20, getContentY() + 3, TEXT_WHITE);
			graphics.text(font, count + " builds", x + 20, getContentY() + 15, TEXT_MUTED);
			graphics.text(font, ">", getContentRight() - 12, getContentY() + 8, TEXT_WHITE);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
			open.run();
			return true;
		}
	}

	private final class PresetList extends ColumnList<PresetList.Entry> {
		PresetList(Minecraft minecraft, int width, int height, int top, int entryHeight) {
			super(minecraft, width, height, top, entryHeight);
		}

		@Override
		public void setSelected(Entry entry) {
			super.setSelected(entry);
			if (entry instanceof LeafEntry leaf) {
				if (custom) selectedPresetName = leaf.name();
				else historicalSelection = leaf.name();
				showPreset(leaf.value());
			}
			if (entry != null) scrollToEntry(entry);
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
				if (getSelected() instanceof FolderEntry folder) folder.open.run();
				else if (getSelected() instanceof LeafEntry) applySelected();
				return true;
			}
			return super.keyPressed(event);
		}

		abstract static class Entry extends ObjectSelectionList.Entry<Entry> {
		}
	}
}
