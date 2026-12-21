package dev.historicaltextures.gametest;

import com.google.gson.Gson;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.pack.OverlayPackManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.SharedConstants;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** One preset per run, in the game's own Debug Mode world. */
public final class DebugWorldTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		String requested = System.getenv("HT_DEBUG_PRESET");
		var version = HistoricalVersion.parseBuild(requested)
				.orElseThrow(() -> new IllegalArgumentException("Unknown historical build: " + requested));
		try {
			Path output = Files.createDirectories(Path.of(System.getenv("HT_DEBUG_DIR"),
					LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))));
			HistoricalTextures.LOGGER.info("[HT-DEBUG] Evidence: {}", output);
			run(context, version, output);
		} catch (IOException error) {
			throw new UncheckedIOException(error);
		}
	}

	private void run(ClientGameTestContext context, HistoricalVersion version, Path output) throws IOException {
		var catalog = HistoricalCatalog.get();
		var preset = BuiltInPresets.resolve(catalog, version);
		if (preset.textureChoices().isEmpty()) throw new AssertionError("No texture evidence for " + version.id());
		Files.writeString(output.resolve("preset.json"), new Gson().toJson(preset));
		var issues = new ArrayList<String>();
		var textures = new AuditTextures(catalog);
		textures.checkChoices(version, preset, issues);
		int pixels = new ArchivePixels(catalog).check(version, preset, issues);
		var audio = new AuditAudio(catalog, output, Path.of(System.getenv("HT_DEBUG_LOOM")));
		var original = ModConfig.get().snapshot("Before debug world");
		int distance = context.computeOnClient(client -> client.options.renderDistance().get());
		boolean hidden = context.computeOnClient(client -> client.gui.hud.isHidden());
		var volumes = new EnumMap<SoundSource, Double>(SoundSource.class);
		int tracks;
		String grid;
		try {
			context.runOnClient(client -> {
				for (var source : SoundSource.values()) {
					var volume = client.options.getSoundSourceOptionInstance(source);
					volumes.put(source, volume.get());
					volume.set(0.0);
				}
				client.options.renderDistance().set(5);
			});
			apply(context, preset, issues);
			context.runOnClient(client -> textures.checkLoaded(client, version, issues));
			tracks = context.computeOnClient(client -> audio.check(client, version, issues));
			try (var world = context.worldBuilder().adjustSettings(settings ->
					settings.setWorldType(settings.getAltPresetList().stream()
							.filter(type -> type.preset() != null && type.preset().is(WorldPresets.DEBUG))
							.findFirst().orElseThrow())).create()) {
				if (!world.getServer().computeOnServer(server ->
						server.overworld().getChunkSource().getGenerator() instanceof DebugLevelSource
								&& server.tickRateManager().isFrozen())) {
					throw new AssertionError("Expected the frozen vanilla debug generator");
				}
				context.runOnClient(client -> { if (!client.gui.hud.isHidden()) client.gui.hud.toggle(); });
				grid = new DebugGrid(context, world, output, issues).inspect();
			}
		} finally {
			context.runOnClient(client -> {
				volumes.forEach((source, value) -> client.options.getSoundSourceOptionInstance(source).set(value));
				client.options.renderDistance().set(distance);
				if (client.gui.hud.isHidden() != hidden) client.gui.hud.toggle();
			});
			apply(context, original, issues);
			Files.write(output.resolve("discrepancies.txt"), issues);
		}
		String summary = "Minecraft " + SharedConstants.getCurrentVersion().id() + " Debug Mode, preset " + version.id()
				+ "\n" + grid + "\n" + preset.textureChoices().size() + " texture choices, " + pixels + " archive comparisons"
				+ "\n" + preset.soundChoices().size() + " historical effects, " + audio.verifiedEffects() + " verified recordings, "
				+ tracks + " music/disc tracks, " + audio.archivedEvents() + " archived music events"
				+ "\n" + issues.size() + " discrepancies\n";
		Files.writeString(output.resolve("completed.txt"), summary);
		HistoricalTextures.LOGGER.info("[HT-DEBUG] {}", summary);
		if (!issues.isEmpty()) throw new AssertionError(issues.getFirst() + " (see " + output + ")");
	}

	private void apply(ClientGameTestContext context, Preset preset, List<String> issues) {
		var result = context.computeOnClient(client -> {
			ModConfig.get().applyPreset(preset);
			return OverlayPackManager.applyChoices(false);
		});
		if (result.hadChoices() != (!preset.textureChoices().isEmpty() || !preset.soundChoices().isEmpty())
				|| result.skipped() != 0 || result.soundsWritten() != preset.soundChoices().size()) issues.add(result.toString());
		var reload = context.computeOnClient(client -> client.reloadResourcePacks());
		context.waitFor(client -> reload.isDone() && client.gui.overlay() == null);
		reload.join();
		var active = ModConfig.get().snapshot(preset.name());
		if (!active.textureChoices().equals(preset.textureChoices()) || !active.soundChoices().equals(preset.soundChoices())
				|| !active.music().equals(preset.music()) || active.hideVillagerHood() != preset.hideVillagerHood()) {
			issues.add("Active client choices differ from " + preset.name());
		}
	}
}
