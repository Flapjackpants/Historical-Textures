package dev.historicaltextures.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.client.MusicPlayback;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.MusicSelection;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

final class MusicScreen extends Screen {
	private enum Filter {
		ALL("All"), BACKGROUND("Background"), DISCS("Discs");
		final String label;
		Filter(String label) { this.label = label; }
	}

	private final Screen parent;
	private final boolean legacy = MusicLibrary.hasCalm4();
	private final List<Row> tracks = new ArrayList<>();
	private final Set<String> enabled = new HashSet<>();
	private String search = "";
	private Filter filter = Filter.ALL;
	private MusicList list;
	private boolean choosingEra;

	MusicScreen(Screen parent) {
		super(Component.literal("Music"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		list = new MusicList();
		if (choosingEra) {
			List<Row> eras = new ArrayList<>();
			eras.add(new Row(null, "Current", "Use the default soundtrack", () -> setEra(MusicSelection.VANILLA)));
			for (String id : BuiltInPresets.MUSIC_MILESTONES.reversed()) {
				var version = HistoricalVersion.parse(id).orElseThrow();
				var selection = MusicSelection.historical(version);
				eras.add(new Row(null, version.label(), selection.paths(legacy).size() + " tracks including discs",
						() -> setEra(selection)));
			}
			list.replaceEntries(eras);
		} else {
			MusicSelection selection = ModConfig.get().music();
			rebuildTracks(selection);
			EditBox query = addRenderableWidget(new EditBox(font, 8, 26, width - 212, 20, Component.literal("Search music")));
			query.setHint(Component.literal("Search music…"));
			query.setValue(search);
			query.setResponder(text -> {
				search = text;
				filterRows();
			});
			button(filter.label, width - 200, 26, 84, () -> {
				filter = Filter.values()[(filter.ordinal() + 1) % Filter.values().length];
				rebuildWidgets();
			});
			String era = selection.version() == null ? "Current" : selection.version();
			button(ColumnList.fit(font, "Era: " + era, 96), width - 112, 26, 104, () -> {
				MusicPlayback.stopPreview();
				choosingEra = true;
				rebuildWidgets();
			});
			button("All shown", 8, height - 28, 62, () -> selectShown(true));
			button("None shown", 74, height - 28, 72, () -> selectShown(false));
			filterRows();
		}
		addRenderableWidget(list);
		button("Back", width - 66, height - 28, 58, this::onClose);
	}

	private void button(String label, int x, int y, int w, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
	}

	private void setEra(MusicSelection selection) {
		ModConfig.get().setMusic(selection);
		search = "";
		filter = Filter.ALL;
		choosingEra = false;
		rebuildWidgets();
	}

	private void rebuildTracks(MusicSelection selection) {
		tracks.clear();
		enabled.clear();
		enabled.addAll(selection.paths(legacy));
		Map<String, Set<String>> contexts = new HashMap<>();
		var era = new MusicSelection(selection.version(), null);
		era.pools(legacy).forEach((event, pool) -> {
			for (var entry : pool) {
				contexts.computeIfAbsent(entry.track().path(), key -> new TreeSet<>()).add(MusicLibrary.contextName(event));
			}
		});
		if (legacy && selection.version() == null) contexts.put(MusicCatalog.CALM4, Set.of("Historic • Overworld"));
		for (var track : MusicCatalog.tracks(legacy)) {
			if (!contexts.containsKey(track.path())) continue;
			String detail = "Java " + track.since() + "  •  " + String.join(", ", contexts.get(track.path()));
			tracks.add(new Row(track, MusicLibrary.label(track), detail, () -> {
				if (!enabled.remove(track.path())) enabled.add(track.path());
				store();
			}));
		}
		tracks.sort(Comparator.comparing((Row row) -> row.track.disc()).thenComparing(row -> row.label, String.CASE_INSENSITIVE_ORDER));
	}

	private void filterRows() {
		String needle = search.strip().toLowerCase(Locale.ROOT);
		list.replaceEntries(tracks.stream()
				.filter(row -> filter == Filter.ALL || (filter == Filter.DISCS) == row.track.disc())
				.filter(row -> (row.label + " " + row.detail + " " + row.track.path()).toLowerCase(Locale.ROOT).contains(needle))
				.toList());
		list.setSelected(null);
		list.setScrollAmount(0);
	}

	private void selectShown(boolean value) {
		if (list.children().isEmpty()) return;
		for (Row row : list.children()) {
			if (value) enabled.add(row.track.path());
			else enabled.remove(row.track.path());
		}
		store();
	}

	private void store() {
		ModConfig config = ModConfig.get();
		MusicSelection era = new MusicSelection(config.music().version(), null);
		config.setMusic(enabled.equals(era.paths(legacy)) ? era : new MusicSelection(era.version(), enabled));
	}

	@Override
	public void removed() {
		MusicPlayback.stopPreview();
		super.removed();
	}

	@Override
	public void onClose() {
		if (choosingEra) {
			choosingEra = false;
			rebuildWidgets();
		} else minecraft.setScreenAndShow(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		String heading = choosingEra ? "Choose music era" : "Music  •  " + enabled.size() + " of " + tracks.size() + " enabled";
		graphics.centeredText(font, Component.literal(heading), width / 2, 10, 0xFFFFFFFF);
		if (list.children().isEmpty()) {
			String hint = tracks.isEmpty() ? "No music in this era." : "No matching tracks.";
			graphics.centeredText(font, Component.literal(hint), width / 2, list.getY() + 12, 0xFFAAAAAA);
		}
	}

	private final class MusicList extends ColumnList<Row> {
		MusicList() {
			super(MusicScreen.this.minecraft, MusicScreen.this.width - 16,
					MusicScreen.this.height - (choosingEra ? 62 : 84), choosingEra ? 28 : 50, 28);
			setX(8);
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (getSelected() != null && (event.key() == InputConstants.KEY_SPACE || event.key() == InputConstants.KEY_RETURN)) {
				Row row = getSelected();
				if (row.track != null && event.key() == InputConstants.KEY_RETURN) MusicPlayback.togglePreview(row.track);
				else row.action.run();
				return true;
			}
			return super.keyPressed(event);
		}
	}

	private final class Row extends ObjectSelectionList.Entry<Row> {
		final MusicCatalog.Track track;
		final String label;
		final String detail;
		final Runnable action;

		Row(MusicCatalog.Track track, String label, String detail, Runnable action) {
			this.track = track;
			this.label = label;
			this.detail = detail;
			this.action = action;
		}

		@Override
		public Component getNarration() {
			String state = track == null ? "" : enabled.contains(track.path()) ? ", enabled" : ", disabled";
			return Component.literal(label + state + ", " + detail);
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
			int x = getContentX() + 5;
			int y = getContentY() + 2;
			if (list.getSelected() == this || hovered) {
				graphics.fill(getContentX(), getContentY(), getContentRight(), getContentBottom(), 0x55335588);
			}
			if (track != null) {
				boolean checked = enabled.contains(track.path());
				graphics.text(font, checked ? "[x]" : "[ ]", x, y + 5, checked ? 0xFF88FF88 : 0xFFAAAAAA);
				x += 20;
			}
			int space = getContentRight() - x - 4;
			if (track != null) {
				space -= 40;
				boolean playing = MusicPlayback.previewing(track);
				int left = getContentRight() - 39;
				graphics.fill(left, y, getContentRight() - 2, y + 19, hovered && mouseX >= left ? 0xFF606060 : 0xFF363636);
				graphics.centeredText(font, Component.literal(playing ? "Stop" : "Play"), left + 18, y + 5, 0xFFFFFFFF);
			}
			graphics.text(font, ColumnList.fit(font, label, space), x, y, 0xFFFFFFFF);
			graphics.text(font, ColumnList.fit(font, detail, space), x, y + 11, 0xFFAAAAAA);
			if (hovered && mouseX < getContentRight() - 40 && (font.width(detail) > space || font.width(label) > space)) {
				graphics.setTooltipForNextFrame(font.split(Component.literal(label + "\n" + detail), Math.min(270, width - 48)), mouseX, mouseY);
			}
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
			list.setSelected(this);
			if (track != null && event.x() >= getContentRight() - 39) MusicPlayback.togglePreview(track);
			else action.run();
			return true;
		}
	}
}
