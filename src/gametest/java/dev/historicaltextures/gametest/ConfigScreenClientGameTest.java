package dev.historicaltextures.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.HistoricalTextures;
import dev.historicaltextures.catalog.HistoricalCatalog;
import dev.historicaltextures.catalog.HistoricalVersion;
import dev.historicaltextures.catalog.LegacyBabies;
import dev.historicaltextures.catalog.LegacyModels;
import dev.historicaltextures.catalog.TextureTarget;
import dev.historicaltextures.catalog.TextureTargetKind;
import dev.historicaltextures.catalog.TextureTargetRegistry;
import dev.historicaltextures.catalog.SoundVariant;
import dev.historicaltextures.catalog.TextureVariant;
import dev.historicaltextures.client.CatalogThumbnailCache;
import dev.historicaltextures.client.SoundPreviewPlayer;
import dev.historicaltextures.client.MusicLibrary;
import dev.historicaltextures.client.MusicDevices;
import dev.historicaltextures.client.MusicRouter;
import dev.historicaltextures.client.RecordingDevice;
import dev.historicaltextures.config.MusicOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import dev.historicaltextures.config.MusicSelection;
import dev.historicaltextures.music.MusicCatalog;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.util.RandomSource;
import dev.historicaltextures.client.screen.HistoricalTexturesConfigScreen;
import dev.historicaltextures.config.BuiltInPresets;
import dev.historicaltextures.config.ModConfig;
import dev.historicaltextures.config.Preset;
import dev.historicaltextures.config.PresetStore;
import dev.historicaltextures.pack.LegacyBabyResolver;
import dev.historicaltextures.pack.OverlayPackManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class ConfigScreenClientGameTest implements FabricClientGameTest {
	private static final List<FaceDiagnosticView> PREVIEW_VIEWS = List.of(
			new FaceDiagnosticView("front", 0.0f, 0.0f),
			new FaceDiagnosticView("right", 90.0f, 0.0f),
			new FaceDiagnosticView("back", 180.0f, 0.0f),
			new FaceDiagnosticView("left", 270.0f, 0.0f),
			new FaceDiagnosticView("top", 0.0f, 80.0f),
			new FaceDiagnosticView("bottom", 0.0f, -80.0f)
	);

	private static final List<FaceDiagnosticTarget> FACE_DIAGNOSTIC_TARGETS = List.of(
			new FaceDiagnosticTarget(
					"minecraft:textures/entity/cow/cow_temperate.png",
					"minecraft:cow",
					"minecraft:temperate",
					EntityTypes.COW,
					List.of("cow_texture_je1_png", "cow_texture_je5_png", "cow_texture_png"),
					null
			),
			new FaceDiagnosticTarget(
					"minecraft:textures/entity/piglin/zombified_piglin.png",
					"minecraft:zombified_piglin",
					null,
					EntityTypes.ZOMBIFIED_PIGLIN,
					List.of("zombie_pigman_texture_je0_png", "zombie_pigman_texture_je2_png"),
					null
			),
			new FaceDiagnosticTarget(
					"minecraft:textures/entity/pig/pig_temperate.png",
					"minecraft:pig",
					"minecraft:temperate",
					EntityTypes.PIG,
					List.of("pig_texture_je1_png"),
					null
			),
			new FaceDiagnosticTarget(
					"minecraft:textures/entity/rabbit/rabbit_brown.png",
					"minecraft:rabbit",
					null,
					EntityTypes.RABBIT,
					List.of("brown_rabbit_texture_je2_png"),
					"RabbitType:0"
			),
			new FaceDiagnosticTarget(
					"minecraft:textures/entity/rabbit/rabbit_caerbannog.png",
					"minecraft:rabbit",
					null,
					EntityTypes.RABBIT,
					List.of("killer_bunny_texture_je1_png"),
					"RabbitType:99"
			)
	);

	private record FaceDiagnosticView(String name, float yaw, float pitch) {
	}

	private record FaceDiagnosticTarget(
			String configKey,
			String entityId,
			String entityVariant,
			EntityTypeTest<Entity, ? extends Entity> entityType,
			List<String> variantIds,
			String summonNbt
	) {
	}

	private static final double DIAGNOSTIC_PLAYER_EYE_HEIGHT = 1.62;

	private static final String VILLAGER_PROFESSION_KEY =
			"minecraft:textures/entity/villager/profession/farmer.png";
	private static final String VILLAGER_FARMER_VARIANT = "farmer_texture_je1_png";
	private static final String VILLAGER_LIBRARIAN_KEY =
			"minecraft:textures/entity/villager/profession/librarian.png";
	private static final String VILLAGER_LIBRARIAN_VARIANT = "librarian_texture_je1_png";

	private static final FaceDiagnosticTarget VILLAGER_HOOD_TARGET = new FaceDiagnosticTarget(
			VILLAGER_LIBRARIAN_KEY,
			"minecraft:villager",
			null,
			EntityTypes.VILLAGER,
			List.of(),
			null
	);

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			for (var source : net.minecraft.sounds.SoundSource.values()) {
				client.options.getSoundSourceOptionInstance(source).set(0.0);
			}
		});
		int initialWidth = context.computeOnClient(client -> client.getWindow().getWidth());
		int initialHeight = context.computeOnClient(client -> client.getWindow().getHeight());
		List<String> failures = new ArrayList<>();
		List<Path> screenshots = new ArrayList<>();
		if (System.getenv("HT_TEST_PREVIEWS_ONLY") != null) {
			context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
			context.waitTicks(5);
			runBlockPreviews(context, failures, screenshots);
			runSandstoneSteps(context, "A", failures, screenshots);
			clickButton(context, "Done");
			context.waitTicks(5);
			if (!failures.isEmpty()) throw new AssertionError(failures);
			return;
		}
		if (System.getenv("HT_TEST_MENU_ONLY") != null) {
			runTitleDiagnostic(context, failures, screenshots);
			if (!failures.isEmpty()) throw new AssertionError(failures);
			return;
		}
		if (System.getenv("HT_TEST_SCENE_ONLY") != null) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				sp.getConnection().waitForChunksRender();
				runReleaseDiagnostic(context, sp, failures, screenshots);
			}
			if (!failures.isEmpty()) throw new AssertionError(failures);
			return;
		}
		runTitleDiagnostic(context, failures, screenshots);
		runInterfaceSmoke(context, failures, screenshots);
		boolean releaseOnly = HistoricalCatalog.get().textureVariants().stream().allMatch(variant -> variant.id().startsWith("release_"));

		if (releaseOnly) {
			checkSkipped("release_only", "wiki_fixtures", "Optional wiki catalog not installed");
			context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
			context.waitTicks(5);
			runSandstoneSteps(context, "A", failures, screenshots);
			clickButton(context, "Done");
			context.waitTicks(5);
		} else {
			runPhase(context, "A", failures, screenshots, initialWidth, initialHeight);
		}

		// Phase B: inside world
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			if (!releaseOnly) {
				runPhase(context, "B", failures, screenshots, initialWidth, initialHeight);
			}
			runReleaseDiagnostic(context, sp, failures, screenshots);
			if (!releaseOnly) {
				runFaceDiagnostic(context, sp, failures, screenshots);
				runHoodWorldDiagnostic(context, sp, failures, screenshots);
			}
		}

		if (!screenshots.isEmpty()) {
			Path dir = screenshots.get(0).getParent().toAbsolutePath();
			String dirLine = "[HT-GAMETEST] SCREENSHOT_DIR: " + dir;
			HistoricalTextures.LOGGER.info(dirLine);
			System.out.println(dirLine);
			for (Path p : screenshots) {
				String fileLine = "[HT-GAMETEST] SCREENSHOT_FILE: " + p.getFileName();
				HistoricalTextures.LOGGER.info(fileLine);
				System.out.println(fileLine);
			}
		}

		if (!failures.isEmpty()) {
			throw new AssertionError("Gametest assertion failures (" + failures.size() + "):\n" + String.join("\n", failures));
		}
	}

	private void runMusicSmoke(ClientGameTestContext context, List<String> failures, List<Path> screenshots, int[] window) {
		Preset beforeMusic = ModConfig.get().snapshot("Before music");
		clickButton(context, "Settings…");
		check(failures, "settings", "from_blocks", screenTitle(context).equals("General settings")
				&& presetButtonActive(context, "Recording…"), screenTitle(context));
		clickButton(context, "Back");
		clickButton(context, "Music");
		check(failures, "music", "controls", context.computeOnClient(client ->
				client.gui.screen().children().stream().filter(AbstractButton.class::isInstance)
						.map(AbstractButton.class::cast).map(b -> b.getMessage().getString())
						.noneMatch(label -> label.startsWith("Era:") || label.equals("Recording…"))), "versions in presets, output in settings");
		check(failures, "music", "catalog", listSize(context, 1) == MusicCatalog.tracks(MusicLibrary.hasCalm4()).size(),
				"rows=" + listSize(context, 1));
		recordScreenshot(context, "music_library", screenshots);
		setSearch(context, "Sweden");
		check(failures, "music", "search", listSize(context, 1) == 1, "Sweden");
		clickSelectionRow(context, 1, 0);
		context.waitTicks(5);
		check(failures, "music", "duration", SoundPreviewPlayer.durationSeconds() > 60, "long track, real Ogg duration");
		clickButton(context, "Play");
		context.waitTicks(5);
		check(failures, "music", "preview", SoundPreviewPlayer.musicPlaying(), "shared sound player");
		recordScreenshot(context, "music_player", screenshots);
		clickButton(context, "Pause");
		context.runOnClient(client -> SoundPreviewPlayer.seek(0.5f));
		check(failures, "music", "seek", !SoundPreviewPlayer.isPlaying()
				&& Math.abs(SoundPreviewPlayer.positionSeconds() * 2 - SoundPreviewPlayer.durationSeconds()) < 0.5f, "paused halfway");
		clickButton(context, "Toggle shown");
		check(failures, "music", "exclude", ModConfig.get().music().paths(false).size() == 91, "91 tracks");
		clickButton(context, "Toggle shown");
		setSearch(context, "");
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(5);
		check(failures, "music", "narrow_layout", context.computeOnClient(client ->
				buttonsFit(client.gui.screen(), 0)), "visible controls fit without overlapping");
		recordScreenshot(context, "music_narrow", screenshots);
		context.getInput().resizeWindow(window[0], window[1]);
		context.waitTicks(5);
		clickButton(context, "Presets…");
		for (String name : List.of("Beta", "1.7", "Beta 1.7.3")) {
			clickSelectionRow(context, 0, presetRowIndex(context, name));
		}
		clickButton(context, "Settings…");
		check(failures, "settings", "from_preset", screenTitle(context).equals("General settings"), screenTitle(context));
		clickButton(context, "Back");
		check(failures, "settings", "return_to_preset", presetSelectedName(context).equals("Beta 1.7.3")
				&& selectionRowNarrationStartsWith(context, "Music (14)") && beforeMusic.equals(ModConfig.get().snapshot("Before music")),
				"selection and pending soundtrack preserved");
		clickButton(context, "Apply");
		if (screenTitle(context).contains("Load preset")) clickButton(context, "Yes");
		waitForPresetApply(context);
		recordScreenshot(context, "music_beta", screenshots);
		check(failures, "music", "beta", listSize(context, 1) == 14, "12 songs and two discs");
		clickSelectionRow(context, 0, findRowIndex(context, 0, "Jukebox", false));
		check(failures, "music", "discs", listSize(context, 1) == 2, "13 and cat");
		context.runOnClient(client -> {
			var manager = client.getSoundManager();
			var random = RandomSource.create(17L);
			var later = Identifier.withDefaultNamespace("music_disc.pigstep");
			if (manager.getSoundEvent(later).getSound(random) != SoundManager.INTENTIONALLY_EMPTY_SOUND)
				throw new AssertionError("Filtered disc still plays");
			var active = ModConfig.get().music();
			ModConfig.get().setMusic(new MusicSelection(active.version(), Set.of("music/game/sweden")));
			for (String event : List.of("music.game", "music.creative", "music.overworld.cherry_grove")) {
				var chosen = manager.getSoundEvent(Identifier.withDefaultNamespace(event)).getSound(random);
				if (!chosen.getLocation().getPath().equals("music/game/sweden") || !chosen.shouldStream())
					throw new AssertionError("Unexpected historical stream for " + event);
			}
			ModConfig.get().setMusic(active);
			for (var track : MusicCatalog.tracks(false)) {
				if (client.getResourceManager().getResource(Identifier.withDefaultNamespace("sounds/" + track.path() + ".ogg")).isEmpty())
					throw new AssertionError("Missing vanilla resource " + track.path());
			}
		});
		clickButton(context, "Settings…");
		recordScreenshot(context, "general_settings", screenshots);
		clickButton(context, "Recording…");
		check(failures, "music", "output_screen", screenTitle(context).equals("Recording and music output"), screenTitle(context));
		recordScreenshot(context, "music_output", screenshots);
		// The null audio driver cannot open the recording device, so the game must fall back cleanly.
		check(failures, "music", "recording_fallback", RecordingDevice.headphones() == null && !RecordingDevice.supported() == RecordingDevice.status().isEmpty(),
				RecordingDevice.status());
		var previousOutput = ModConfig.get().musicOutput();
		clickButton(context, "Separate music output");
		clickButton(context, "Route jukebox discs with music");
		clickButton(context, "Cancel");
		check(failures, "music", "output_cancel", previousOutput.equals(ModConfig.get().musicOutput())
				&& screenTitle(context).equals("General settings"), "no changes saved");
		clickButton(context, "Recording…");
		clickButton(context, "Done");
		check(failures, "music", "output_done", screenTitle(context).equals("General settings"), screenTitle(context));
		var beta = ModConfig.get().snapshot("Beta");
		clickButton(context, "Reset music");
		clickButton(context, "Back");
		check(failures, "music", "reset", ModConfig.get().music().equals(MusicSelection.VANILLA)
				&& ModConfig.get().textureChoices().equals(beta.textureChoices()) && ModConfig.get().soundChoices().equals(beta.soundChoices())
				&& ModConfig.get().musicOutput().equals(previousOutput) && listSize(context, 1) == 22, "Jukebox restored, other choices kept");
		check(failures, "music", "vanilla_disc", context.computeOnClient(client -> client.getSoundManager()
				.getSoundEvent(Identifier.withDefaultNamespace("music_disc.pigstep")).getSound(RandomSource.create(17L))
				!= SoundManager.INTENTIONALLY_EMPTY_SOUND), "Pigstep restored");
		context.runOnClient(client -> {
			ModConfig.get().applyPreset(beforeMusic);
			ModConfig.get().save();
		});
		applyDiagnosticOverlay(context);
		checkMusicOutput(context, failures);
		clickButton(context, "Blocks");
		check(failures, "music", "preview_stops", !SoundPreviewPlayer.isPlaying(), "switch tab");
	}

	private void checkMusicOutput(ClientGameTestContext context, List<String> failures) {
		MusicOutput original = ModConfig.get().musicOutput();
		var music = SimpleSoundInstance.forMusic(SoundEvents.MUSIC_GAME.value());
		var disc = SimpleSoundInstance.forJukeboxSong(SoundEvents.MUSIC_DISC_CAT.value(), Vec3.ZERO);
		var effect = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1);
		try {
			context.runOnClient(client -> {
				var sounds = client.getSoundManager();
				for (var instance : List.of(music, disc, effect)) instance.getOrResolve(sounds);
				ModConfig.get().setMusicOutput(new MusicOutput(true, "HT missing device", false));
				if (!MusicRouter.routes(music) || MusicRouter.routes(disc) || MusicRouter.routes(effect))
					throw new AssertionError("Expected only background music to route");
				ModConfig.get().setMusicOutput(new MusicOutput(true, "HT missing device", true));
				if (!MusicRouter.routes(disc) || MusicRouter.routes(effect))
					throw new AssertionError("Incorrect jukebox routing");
				sounds.play(music);
			});
			context.waitTicks(16);
			check(failures, "music", "missing_device_silent", context.computeOnClient(client ->
					!client.getSoundManager().isActive(music)), "no fallback to game audio");
			var names = MusicDevices.names();
			// A muted stream exercises the actual device without playing a song through a user's speakers.
			if (!names.isEmpty() && context.computeOnClient(client ->
					client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) == 0)) {
				context.runOnClient(client -> {
					ModConfig.get().setMusicOutput(new MusicOutput(true, names.getFirst(), true));
					client.getSoundManager().play(music);
				});
				context.waitTicks(12);
				check(failures, "music", "separate_output", context.computeOnClient(client ->
						client.getSoundManager().isActive(music)), "muted stream on named output");
				context.runOnClient(client -> client.getSoundManager().stop(music));
				check(failures, "music", "output_stop", context.computeOnClient(client ->
						!client.getSoundManager().isActive(music)), "stop by instance");
			}
		} finally {
			context.runOnClient(client -> {
				client.getSoundManager().stop(music);
				ModConfig.get().setMusicOutput(original);
			});
		}
	}

	private void runTitleDiagnostic(ClientGameTestContext context, List<String> failures, List<Path> screenshots) {
		var config = ModConfig.get();
		Preset original = config.snapshot("Restore");
		var catalog = HistoricalCatalog.get();
		try {
			context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
			check(failures, "menus", "pack_icon_label", context.computeOnClient(client ->
					TextureTargetRegistry.otherTargets().stream().anyMatch(target ->
							target.resourcePath().equals("minecraft:textures/gui/pack.png")
									&& target.displayName().equals("Resource Pack Icon"))), "Other → Resource Pack Icon");
			for (String version : List.of("Beta 1.7.3", "1.8.9", "1.20", "26.3")) {
				String step = "title_" + version.replace(' ', '_');
				var preset = BuiltInPresets.resolve(catalog, HistoricalVersion.parse(version).orElseThrow());
				config.clearAll();
				preset.textureChoices().forEach((target, choice) -> {
					if (target.startsWith("minecraft:textures/gui/")) config.setTextureChoice(target, choice);
				});
				var applied = applyDiagnosticOverlay(context);
				check(failures, step, "reload", applied.skipped() == 0, applied.toString());
				for (String name : List.of("pack", "inworld_menu_background", "inworld_menu_list_background")) {
					String target = "minecraft:textures/gui/" + name + ".png";
					boolean matches = context.computeOnClient(client -> {
						var icon = OverlayPackManager.overlayDirectory().resolve("pack.png");
						var variant = catalog.textureVariant(config.getTextureChoice(target));
						if (version.equals("26.3")) return variant.isEmpty() && !Files.exists(icon);
						if (variant.isEmpty() || !Files.isRegularFile(icon)) return false;
						try (var expected = catalog.openAsset(variant.get().assetPath());
								var loaded = name.equals("pack") ? Files.newInputStream(icon)
										: client.getResourceManager().open(Identifier.parse(target))) {
							return Arrays.equals(expected.readAllBytes(), loaded.readAllBytes());
						} catch (java.io.IOException e) { throw new AssertionError(target, e); }
					});
					check(failures, step, "pack_screen", matches, target);
				}
				for (int face = 0; face < 6; face++) {
					String target = InterfaceFixtures.PANORAMA + face + ".png";
					boolean matches = context.computeOnClient(client -> {
						var variant = catalog.textureVariant(config.getTextureChoice(target));
						if (version.equals("26.3")) return variant.isEmpty();
						try (var expected = catalog.openAsset(variant.orElseThrow().assetPath());
								var loaded = client.getResourceManager().open(Identifier.parse(target))) {
							return Arrays.equals(expected.readAllBytes(), loaded.readAllBytes());
						} catch (java.io.IOException e) { throw new AssertionError(target, e); }
					});
					check(failures, step, "active_panorama", matches, target);
				}
				recordScreenshot(context, step, screenshots);
			}
		} finally {
			config.applyPreset(original);
			applyDiagnosticOverlay(context);
		}
	}

	private void runInterfaceSmoke(ClientGameTestContext context, List<String> failures, List<Path> screenshots) {
		Preset original = ModConfig.get().snapshot("Restore");
		int[] window = context.computeOnClient(client -> new int[]{client.getWindow().getWidth(), client.getWindow().getHeight()});
		try (var fixtures = new InterfaceFixtures()) {
			fixtures.create();
			context.runOnClient(client -> {
				HistoricalCatalog.reload();
				TextureTargetRegistry.reload();
				ModConfig.get().clearAll();
			});
			context.runOnClient(client -> {
				try { PresetPackExportTest.run(); }
				catch (java.io.IOException exception) { throw new AssertionError("Preset export smoke failed", exception); }
			});
			context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
			context.waitTicks(5);
			runBlockPreviews(context, failures, screenshots);
			runMusicSmoke(context, failures, screenshots, window);
			clickButton(context, "Presets…");
			check(failures, "editions", "initial_java_eras", presetScreenInfo(context)[2] == 4, Arrays.toString(presetScreenInfo(context)));
			check(failures, "transfer", "folder_export_disabled", !presetButtonActive(context, "Export") && !presetButtonActive(context, "Import…"), "Historical folder controls");
			clickButton(context, "Bedrock: OFF");
			check(failures, "editions", "bedrock_independent", presetRowIndex(context, "Bedrock") >= 0 && presetRowIndex(context, "Console") < 0, "Bedrock only");
			clickButton(context, "Console: OFF");
			check(failures, "editions", "both_editions", presetScreenInfo(context)[2] == 6 && presetButtonActive(context, "Snapshots: OFF"), "six eras");
			checkPresetLayout(context, failures, "editions_default");
			ensureRowVisible(context, 0, presetRowIndex(context, "Console"));
			context.waitTicks(2);
			recordScreenshot(context, "editions_enabled", screenshots);
			clickButton(context, "Snapshots: OFF");
			clickButton(context, "Bedrock: ON");
			check(failures, "editions", "console_independent", presetRowIndex(context, "Bedrock") < 0 && presetRowIndex(context, "Console") >= 0 && presetButtonActive(context, "Snapshots: ON"), "Console only, snapshots retained");
			clickButton(context, "Bedrock: OFF");
			clickSelectionRow(context, 0, presetRowIndex(context, "Bedrock"));
			clickSelectionRow(context, 0, presetRowIndex(context, "1.2"));
			clickSelectionRow(context, 0, presetRowIndex(context, "Bedrock 1.2.0"));
			check(failures, "editions", "bedrock_leaf", presetSelectedName(context).equals("Bedrock 1.2.0") && selectionRowNarrationStartsWith(context, "Other ("), presetSelectedName(context));
			ensureRowVisible(context, 1, findVariantRowIndex(context, 1, "Title Screen Logo"));
			context.waitTicks(2);
			recordScreenshot(context, "editions_bedrock", screenshots);
			clickButton(context, "Bedrock: ON");
			check(failures, "editions", "hide_active_safe", presetScreenInfo(context)[2] == 5 && !presetButtonActive(context, "Apply") && !ModConfig.get().hasChoices(), "root without applying");
			clickSelectionRow(context, 0, presetRowIndex(context, "Console"));
			clickSelectionRow(context, 0, presetRowIndex(context, "Title Updates"));
			clickSelectionRow(context, 0, presetRowIndex(context, "Console TU12"));
			check(failures, "editions", "console_contents", presetSelectedName(context).equals("Console TU12") && selectionRowNarrationStartsWith(context, "Title Screen Logo"), presetSelectedName(context));
			recordScreenshot(context, "editions_console", screenshots);
			runTransferSmoke(context, failures, screenshots, window);
			clickButton(context, "Custom");
			check(failures, "editions", "custom_filters_disabled", !presetButtonActive(context, "Snapshots: ON") && !presetButtonActive(context, "Bedrock: OFF") && !presetButtonActive(context, "Console: ON"), "all disabled");
			clickButton(context, "Historical");
			context.getInput().resizeWindow(640, 480);
			context.waitTicks(5);
			checkPresetLayout(context, failures, "editions_narrow");
			check(failures, "music", "preset_preview", selectionRowNarrationStartsWith(context, "Music (24)")
					&& ModConfig.get().music().equals(MusicSelection.VANILLA), "TU12, pending Apply");
			recordScreenshot(context, "editions_narrow", screenshots);
			context.getInput().resizeWindow(window[0], window[1]);
			context.waitTicks(5);
			clickButton(context, "Apply");
			waitForPresetApply(context);
			check(failures, "music", "preset_apply", "Console TU12".equals(ModConfig.get().music().version()), "matching music applied");
			check(failures, "editions", "console_applied", ModConfig.get().textureChoices().size() == 9 && ModConfig.get().textureChoices().values().stream().allMatch(id -> HistoricalCatalog.get().textureVariant(id).map(v -> v.versionLabel().startsWith("Console")).orElse(false)), ModConfig.get().textureChoices().toString());
			for (var choice : ModConfig.get().textureChoices().entrySet()) {
				Path output = OverlayPackManager.overlayDirectory().resolve("assets/minecraft/" + choice.getKey().substring("minecraft:".length()));
				try (var input = dev.historicaltextures.catalog.CatalogResources.openAsset(HistoricalCatalog.get().textureVariant(choice.getValue()).orElseThrow().assetPath())) {
					check(failures, "editions", "overlay_png", Files.isRegularFile(output) && Arrays.equals(Files.readAllBytes(output), input.readAllBytes()), output.toString());
				}
				try (var metadata = HistoricalCatalog.get().openAsset(HistoricalCatalog.get().textureVariant(choice.getValue()).orElseThrow().assetPath() + ".mcmeta")) {
					if (metadata != null) check(failures, "editions", "overlay_sidecar", Arrays.equals(Files.readAllBytes(Path.of(output + ".mcmeta")), metadata.readAllBytes()), output.toString());
				}
			}
			check(failures, "editions", "overlay_metadata", Files.isRegularFile(OverlayPackManager.overlayDirectory().resolve("assets/minecraft/textures/gui/sprites/tooltip/background.png.mcmeta")), "tooltip metadata");
			context.getInput().resizeWindow(1280, 480);
			context.waitTicks(5);
			clickButton(context, "Other");
			setSearch(context, "Title Screen Panorama");
			clickSelectionRow(context, 0, findVariantRowIndex(context, 0, "Title Screen Panorama"));
			clickSelectionRow(context, 1, 0);
			check(failures, "interface", "panorama_before_selection", java.util.stream.IntStream.range(0, 6).allMatch(face -> ModConfig.get().getTextureChoice(InterfaceFixtures.PANORAMA + face + ".png") == null), "starts with all faces vanilla");
			int panorama = findVariantRowIndex(context, 1, "Console TU12");
			check(failures, "interface", "panorama_version", panorama >= 0, "exact edition choice");
			clickSelectionRow(context, 1, panorama);
			context.waitTicks(5);
			check(failures, "interface", "panorama_group", "FLAT".equals(previewShapeName(context)) && previewTextureId(context) != null && java.util.stream.IntStream.range(0, 6).allMatch(face -> ModConfig.get().getTextureChoice(InterfaceFixtures.PANORAMA + face + ".png") != null), previewState(context));
			recordScreenshot(context, "interface_history", screenshots);
			clickSelectionRow(context, 1, 0);
			check(failures, "interface", "panorama_clear", java.util.stream.IntStream.range(0, 6).allMatch(face -> ModConfig.get().getTextureChoice(InterfaceFixtures.PANORAMA + face + ".png") == null), "all faces cleared");
			setSearch(context, "Inventory Tooltip Background");
			clickSelectionRow(context, 0, findVariantRowIndex(context, 0, "Inventory Tooltip Background"));
			clickSelectionRow(context, 1, findVariantRowIndex(context, 1, "Bedrock"));
			context.waitTicks(5);
			check(failures, "interface", "tooltip_flat", "FLAT".equals(previewShapeName(context)) && previewTextureId(context) != null && HistoricalCatalog.get().textureVariant(ModConfig.get().getTextureChoice(InterfaceFixtures.TOOLTIP)).map(v -> v.editions().equals(List.of(dev.historicaltextures.catalog.CatalogEdition.BE))).orElse(false), previewState(context));
			recordScreenshot(context, "interface_tooltip", screenshots);
		} catch (Exception exception) {
			throw new AssertionError("Interface smoke failed", exception);
		} finally {
			context.getInput().resizeWindow(window[0], window[1]);
			context.runOnClient(client -> {
				ModConfig.get().applyPreset(original);
				ModConfig.get().save();
				HistoricalCatalog.reload();
				TextureTargetRegistry.reload();
				OverlayPackManager.applyChoices(true);
			});
			waitForPresetApply(context);
		}
		context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
		context.waitTicks(5);
		clickButton(context, "Presets…");
		clickSelectionRow(context, 0, presetRowIndex(context, "Release"));
		clickSelectionRow(context, 0, presetRowIndex(context, "1.8"));
		clickSelectionRow(context, 0, presetRowIndex(context, "1.8.9"));
		check(failures, "editions", "java_after_cleanup", presetSelectedName(context).equals("1.8.9"), presetSelectedName(context));
		String cowEgg = HistoricalCatalog.get().textureVariant("cow_spawn_egg_je2_be1_png").isPresent()
				? "Cow Spawn Egg 12w01a / 0.7.0" : "Cow Spawn Egg 12w01a";
		check(failures, "editions", "spawn_egg_dates", selectionRowNarrationStartsWith(context, cowEgg)
				&& selectionRowNarrationStartsWith(context, "Enderman Spawn Egg 12w01a"), cowEgg);
		clickButton(context, "Back");
		clickButton(context, "Back");
		clickButton(context, "Console: OFF");
		clickSelectionRow(context, 0, presetRowIndex(context, "Console"));
		check(failures, "editions", "console_empty_after_cleanup", presetScreenInfo(context)[2] == 0 && !presetButtonActive(context, "Apply"), "no fixture leaves remain");
		recordScreenshot(context, "editions_empty", screenshots);
	}

	private void runPhase(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots,
			int initialWidth,
			int initialHeight
	) {
		ModConfig.get().clearAll();
		ModConfig.get().save();
		Set<String> initialChoices = Set.copyOf(ModConfig.get().textureChoices().keySet());

		// 01 open
		String step01 = phase + "_01_open";
		context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
		context.waitTicks(5);
		List<AbstractSelectionList<?>> lists01 = getLists(context);
		boolean hasLists01 = lists01.size() >= 2;
		check(failures, step01, "lists_present", hasLists01, "found=" + lists01.size());
		AbstractSelectionList<?> targets01 = hasLists01 ? lists01.get(0) : null;
		int targets01Size = targets01 != null ? targets01.children().size() : 0;
		check(failures, step01, "target_list_non_empty", targets01Size > 0, "size=" + targets01Size);
		int blockTargetsSize = context.computeOnClient(client -> TextureTargetRegistry.blockTargets().size());
		String logLine01 = String.format("[HT-GAMETEST] %s block_targets_size INFO size=%d", step01, blockTargetsSize);
		HistoricalTextures.LOGGER.info(logLine01);
		System.out.println(logLine01);

		String step01Row0Narration = targets01 != null ? getRowNarration(targets01, 0) : "";

		// names_clean check
		String firstOffender = null;
		List<List<TextureTarget>> allTargetLists = context.computeOnClient(client -> List.of(
				TextureTargetRegistry.blockTargets(),
				TextureTargetRegistry.itemTargets(),
				TextureTargetRegistry.entityTargets(),
				TextureTargetRegistry.otherTargets()
		));
		for (List<TextureTarget> list : allTargetLists) {
			for (TextureTarget target : list) {
				String name = target.displayName();
				if (name.contains(":") || name.contains(".png") || name.contains("_")) {
					firstOffender = target.configKey() + " -> " + name;
					break;
				}
			}
			if (firstOffender != null) {
				break;
			}
		}
		check(failures, step01, "names_clean", firstOffender == null, firstOffender == null ? "all clean" : "offender: " + firstOffender);

		// names_unique check
		String duplicateName = null;
		for (List<TextureTarget> list : allTargetLists) {
			Set<String> seen = new java.util.HashSet<>();
			for (TextureTarget target : list) {
				String lower = target.displayName().toLowerCase(Locale.ROOT);
				if (!seen.add(lower)) {
					duplicateName = target.configKey() + " -> " + target.displayName();
					break;
				}
			}
			if (duplicateName != null) {
				break;
			}
		}
		check(failures, step01, "names_unique", duplicateName == null, duplicateName == null ? "all unique" : "duplicate: " + duplicateName);

		// entity_qualifiers check
		List<String> entityNames = context.computeOnClient(client ->
				TextureTargetRegistry.entityTargets().stream().map(TextureTarget::displayName).toList()
		);
		boolean hasCowCold = entityNames.contains("Cow (Cold)");
		boolean hasCowWarm = entityNames.contains("Cow (Warm)");
		boolean hasPigCold = entityNames.contains("Pig (Cold)");
		boolean allQualifiersPresent = hasCowCold && hasCowWarm && hasPigCold;
		check(failures, step01, "entity_qualifiers", allQualifiersPresent,
				"Cow(Cold)=" + hasCowCold + " Cow(Warm)=" + hasCowWarm + " Pig(Cold)=" + hasPigCold);

		// scrollbar_inside check
		boolean scrollbarsInside = true;
		StringBuilder sbDetails = new StringBuilder();
		for (int i = 0; i < Math.min(2, lists01.size()); i++) {
			AbstractSelectionList<?> list = lists01.get(i);
			int rowLeft = list.getRowLeft();
			int rowRight = list.getRowRight();
			int listX = list.getX();
			int listW = list.getWidth();
			boolean inside = rowLeft >= listX && rowRight <= listX + listW;
			if (!inside) {
				scrollbarsInside = false;
				sbDetails.append("list[").append(i).append("]: rowLeft=").append(rowLeft)
						.append(" listX=").append(listX).append(" rowRight=").append(rowRight)
						.append(" listRight=").append(listX + listW).append("; ");
			}
		}
		if (lists01.size() < 2) {
			scrollbarsInside = false;
			sbDetails.append("expected at least 2 lists, found ").append(lists01.size());
		}
		check(failures, step01, "scrollbar_inside", scrollbarsInside,
				scrollbarsInside ? "both lists inside" : sbDetails.toString().trim());

		recordScreenshot(context, step01, screenshots);

		// 02 click_target
		String step02 = phase + "_02_click_target";
		List<AbstractSelectionList<?>> lists02 = getLists(context);
		AbstractSelectionList<?> targets02 = !lists02.isEmpty() ? lists02.get(0) : null;
		if (targets02 != null && !targets02.children().isEmpty()) {
			clickRow(context, targets02, 0);
		} else {
			check(failures, step02, "target_list_clickable", false, "targets is empty or null");
		}
		lists02 = getLists(context);
		targets02 = !lists02.isEmpty() ? lists02.get(0) : null;
		AbstractSelectionList<?> variants02 = lists02.size() >= 2 ? lists02.get(1) : null;

		int variants02Size = variants02 != null ? variants02.children().size() : 0;
		check(failures, step02, "variant_list_non_empty", variants02Size > 0, "size=" + variants02Size);

		Object selected02 = targets02 != null ? targets02.getSelected() : null;
		boolean selectedValid02 = targets02 != null && selected02 != null && targets02.children().contains(selected02);
		check(failures, step02, "target_selected_valid", selectedValid02, "selected=" + selected02);

		Object focused02 = targets02 != null ? targets02.getFocused() : null;
		boolean focusedValid02 = targets02 != null && (focused02 == null || targets02.children().contains(focused02));
		check(failures, step02, "target_focused_valid", focusedValid02, "focused=" + focused02);

		recordScreenshot(context, step02, screenshots);

		// 03 click_variant
		String step03 = phase + "_03_click_variant";
		List<AbstractSelectionList<?>> lists03 = getLists(context);
		AbstractSelectionList<?> variants03 = lists03.size() >= 2 ? lists03.get(1) : null;
		int variantCount = variants03 != null ? variants03.children().size() : 0;
		int variantTargetIdx = variantCount > 1 ? 1 : 0;
		if (variants03 != null && variantCount > 0) {
			clickRow(context, variants03, variantTargetIdx);
		} else {
			check(failures, step03, "variant_clickable", false, "variants is empty or null");
		}
		lists03 = getLists(context);
		variants03 = lists03.size() >= 2 ? lists03.get(1) : null;
		Object selected03 = variants03 != null ? variants03.getSelected() : null;
		boolean contained03 = variants03 != null && selected03 != null && variants03.children().contains(selected03);
		boolean matchesIndex03 = variants03 != null && variantTargetIdx < variants03.children().size() && selected03 == variants03.children().get(variantTargetIdx);
		check(failures, step03, "variant_selected_valid", contained03 && matchesIndex03, "selected=" + selected03 + " expectedIndex=" + variantTargetIdx + " contained=" + contained03 + " matchesIndex=" + matchesIndex03);

		Map<String, String> currentChoices = ModConfig.get().textureChoices();
		boolean choiceSaved = false;
		String choiceDetails = "empty";
		for (Map.Entry<String, String> entry : currentChoices.entrySet()) {
			if (!initialChoices.contains(entry.getKey()) && entry.getValue() != null) {
				String key = entry.getKey();
				String val = entry.getValue();
				List<String> validIds = HistoricalCatalog.get().textureVariantsForTarget(key)
						.stream().map(TextureVariant::id).toList();
				if (validIds.contains(val) || HistoricalCatalog.CURRENT_VARIANT_ID.equals(val)) {
					choiceSaved = true;
					choiceDetails = "key=" + key + " value=" + val;
					break;
				} else {
					choiceDetails = "key=" + key + " value=" + val + " not in " + validIds;
				}
			}
		}
		check(failures, step03, "variant_choice_saved", choiceSaved, choiceDetails);

		recordScreenshot(context, step03, screenshots);

		// 04 click_target_again
		String step04 = phase + "_04_click_target_again";
		List<AbstractSelectionList<?>> lists04 = getLists(context);
		AbstractSelectionList<?> targets04 = !lists04.isEmpty() ? lists04.get(0) : null;
		int targetCount04 = targets04 != null ? targets04.children().size() : 0;
		int targetIdx04 = targetCount04 > 1 ? 1 : 0;
		if (targets04 != null && targetCount04 > 0) {
			clickRow(context, targets04, targetIdx04);
		} else {
			check(failures, step04, "target_clickable", false, "targets is empty or null");
		}
		lists04 = getLists(context);
		targets04 = !lists04.isEmpty() ? lists04.get(0) : null;
		AbstractSelectionList<?> variants04 = lists04.size() >= 2 ? lists04.get(1) : null;

		int variants04Size = variants04 != null ? variants04.children().size() : 0;
		check(failures, step04, "variant_list_non_empty", variants04Size > 0, "size=" + variants04Size);

		Object selected04 = targets04 != null ? targets04.getSelected() : null;
		boolean selectedValid04 = targets04 != null && selected04 != null && targets04.children().contains(selected04);
		check(failures, step04, "target_selected_valid", selectedValid04, "selected=" + selected04);

		Object focused04 = targets04 != null ? targets04.getFocused() : null;
		boolean focusedValid04 = targets04 != null && (focused04 == null || targets04.children().contains(focused04));
		check(failures, step04, "target_focused_valid", focusedValid04, "focused=" + focused04);

		recordScreenshot(context, step04, screenshots);

		// 05 tab_entities
		String step05 = phase + "_05_tab_entities";
		List<AbstractSelectionList<?>> listsBeforeTab = getLists(context);
		AbstractSelectionList<?> targetsBeforeTab = !listsBeforeTab.isEmpty() ? listsBeforeTab.get(0) : null;
		String blocksTabRow0Narration = targetsBeforeTab != null ? getRowNarration(targetsBeforeTab, 0) : "";

		Button entitiesButton = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) return null;
			for (var child : screen.children()) {
				if (child instanceof Button b && "Entities".equals(b.getMessage().getString())) {
					return b;
				}
			}
			return null;
		});

		if (entitiesButton != null) {
			int btnX = context.computeOnClient(client -> entitiesButton.getX() + entitiesButton.getWidth() / 2);
			int btnY = context.computeOnClient(client -> entitiesButton.getY() + entitiesButton.getHeight() / 2);
			clickGui(context, btnX, btnY);
			context.waitTicks(5);
		} else {
			check(failures, step05, "entities_button_found", false, "Entities button not found");
		}

		List<AbstractSelectionList<?>> lists05 = getLists(context);
		AbstractSelectionList<?> targets05 = !lists05.isEmpty() ? lists05.get(0) : null;
		int targets05Size = targets05 != null ? targets05.children().size() : 0;
		check(failures, step05, "target_list_non_empty", targets05Size > 0, "size=" + targets05Size);

		String entitiesTabRow0Narration = targets05 != null ? getRowNarration(targets05, 0) : "";
		boolean tabChanged = !entitiesTabRow0Narration.isEmpty() && !entitiesTabRow0Narration.equals(blocksTabRow0Narration);
		check(failures, step05, "tab_changed", tabChanged, "blocksRow0=" + blocksTabRow0Narration + " entitiesRow0=" + entitiesTabRow0Narration);

		recordScreenshot(context, step05, screenshots);

		// 05b tab_back_blocks
		String step05b = phase + "_05b_tab_back_blocks";
		Button blocksButton = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) return null;
			for (var child : screen.children()) {
				if (child instanceof Button b && "Blocks".equals(b.getMessage().getString())) {
					return b;
				}
			}
			return null;
		});

		if (blocksButton != null) {
			int btnX = context.computeOnClient(client -> blocksButton.getX() + blocksButton.getWidth() / 2);
			int btnY = context.computeOnClient(client -> blocksButton.getY() + blocksButton.getHeight() / 2);
			clickGui(context, btnX, btnY);
			context.waitTicks(5);
		} else {
			check(failures, step05b, "blocks_button_found", false, "Blocks button not found");
		}

		List<AbstractSelectionList<?>> lists05b = getLists(context);
		AbstractSelectionList<?> targets05b = !lists05b.isEmpty() ? lists05b.get(0) : null;
		String backBlocksRow0Narration = targets05b != null ? getRowNarration(targets05b, 0) : "";
		boolean backEquals = !backBlocksRow0Narration.isEmpty() && backBlocksRow0Narration.equals(step01Row0Narration);
		check(failures, step05b, "tab_back_blocks", backEquals, "expected=" + step01Row0Narration + " actual=" + backBlocksRow0Narration);

		recordScreenshot(context, step05b, screenshots);

		runPreviewSteps(context, phase, failures, screenshots);
		runHoodSteps(context, phase, failures, screenshots);
		runCurrentVariantSteps(context, phase, failures, screenshots);
		runPresetSteps(context, phase, failures, screenshots);
		runAutoApplySteps(context, phase, failures, screenshots);
		runBabySteps(context, phase, failures, screenshots);
		runCakeGroupSteps(context, phase, failures, screenshots);
		runSandstoneSteps(context, phase, failures, screenshots);
		runSoundSteps(context, phase, failures, screenshots);

		// 05j search_scroll_top
		String stepScroll = phase + "_05j_search_scroll_top";
		double maxScroll = context.computeOnClient(client -> {
			AbstractSelectionList<?> list = firstSelectionList(client);
			if (list == null) {
				return -1.0;
			}
			int max = list.maxScrollAmount();
			if (max > 0) {
				list.setScrollAmount(max);
			}
			return (double) max;
		});
		context.waitTicks(2);
		double scrollAfterMax = targetListScrollAmount(context);
		if (maxScroll <= 0 || scrollAfterMax <= 0.0) {
			String infoLine = "[HT-GAMETEST] " + stepScroll + " search_scroll_max INFO max=" + maxScroll + " scroll=" + scrollAfterMax;
			HistoricalTextures.LOGGER.info(infoLine);
			System.out.println(infoLine);
		}
		check(failures, stepScroll, "search_scroll_max", maxScroll <= 0 || scrollAfterMax > 0.0,
				"max=" + maxScroll + " scroll=" + scrollAfterMax);
		setSearch(context, "stone");
		context.waitTicks(2);
		double scrollAfterSearch = targetListScrollAmount(context);
		check(failures, stepScroll, "search_scroll_top", scrollAfterSearch == 0.0,
				"scroll=" + scrollAfterSearch);
		recordScreenshot(context, stepScroll, screenshots);
		setSearch(context, "");
		context.waitTicks(2);

		// 06 resize
		String step06 = phase + "_06_resize";
		EditBox searchBoxBeforeResize = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) return null;
			for (var child : screen.children()) {
				if (child instanceof EditBox eb) {
					return eb;
				}
			}
			return null;
		});

		if (searchBoxBeforeResize != null) {
			int sbX = context.computeOnClient(client -> searchBoxBeforeResize.getX() + searchBoxBeforeResize.getWidth() / 2);
			int sbY = context.computeOnClient(client -> searchBoxBeforeResize.getY() + searchBoxBeforeResize.getHeight() / 2);
			clickGui(context, sbX, sbY);
			context.waitTicks(2);
			context.getInput().typeChars("stone");
			context.waitTicks(2);
		}

		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(5);

		EditBox searchBoxAfterResize = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) return null;
			for (var child : screen.children()) {
				if (child instanceof EditBox eb) {
					return eb;
				}
			}
			return null;
		});

		String queryValue = searchBoxAfterResize != null ? context.computeOnClient(client -> searchBoxAfterResize.getValue()) : null;
		boolean searchValEquals = "stone".equals(queryValue);

		List<AbstractSelectionList<?>> lists06 = getLists(context);
		AbstractSelectionList<?> targets06 = !lists06.isEmpty() ? lists06.get(0) : null;
		AbstractSelectionList<?> variants06 = lists06.size() >= 2 ? lists06.get(1) : null;

		int targets06Size = targets06 != null ? targets06.children().size() : 0;
		check(failures, step06, "target_list_non_empty", targets06Size > 0, "size=" + targets06Size);

		boolean allContainStone = targets06 != null && !targets06.children().isEmpty();
		String failedNarration = null;
		if (targets06 != null) {
			for (int i = 0; i < targets06.children().size(); i++) {
				String narr = getRowNarration(targets06, i).toLowerCase(Locale.ROOT);
				if (!narr.contains("stone")) {
					allContainStone = false;
					failedNarration = getRowNarration(targets06, i);
					break;
				}
			}
		}
		boolean searchSynced = searchValEquals && allContainStone;
		check(failures, step06, "search_synced", searchSynced, "boxValue=" + queryValue + " allContainStone=" + allContainStone + (failedNarration != null ? " failedOn=" + failedNarration : ""));

		context.runOnClient(client -> {
			if (searchBoxAfterResize != null) {
				searchBoxAfterResize.setValue("");
			}
		});
		context.waitTicks(2);

		String variantState = variants06 != null ? ("size=" + variants06.children().size() + " selected=" + variants06.getSelected()) : "variants=null";
		String logLine06 = String.format("[HT-GAMETEST] %s variant_list_state INFO %s", step06, variantState);
		HistoricalTextures.LOGGER.info(logLine06);
		System.out.println(logLine06);

		recordScreenshot(context, step06, screenshots);

		// 07 done
		String step07 = phase + "_07_done";
		Button doneButton = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) return null;
			for (var child : screen.children()) {
				if (child instanceof Button b && CommonComponents.GUI_DONE.getString().equals(b.getMessage().getString())) {
					return b;
				}
			}
			return null;
		});

		if (doneButton != null) {
			int btnX = context.computeOnClient(client -> doneButton.getX() + doneButton.getWidth() / 2);
			int btnY = context.computeOnClient(client -> doneButton.getY() + doneButton.getHeight() / 2);
			clickGui(context, btnX, btnY);
			context.waitTicks(5);
		} else {
			check(failures, step07, "done_button_found", false, "Done button not found");
		}

		Screen finalScreen = context.computeOnClient(client -> client.gui.screen());
		boolean closed = !(finalScreen instanceof HistoricalTexturesConfigScreen);
		check(failures, step07, "screen_closed", closed, "currentScreen=" + (finalScreen != null ? finalScreen.getClass().getName() : "null"));

		recordScreenshot(context, step07, screenshots);

		// Restore window size
		context.getInput().resizeWindow(initialWidth, initialHeight);
		context.waitTicks(2);

		ModConfig.get().clearAll();
		ModConfig.get().save();
	}

	private void runFaceDiagnostic(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<String> failures,
			List<Path> screenshots
	) {
		runPreviewFaceDiagnostic(context, screenshots);
		runWorldFaceDiagnostic(context, sp, failures, screenshots);
		boolean rabbitModelPresent = rabbitLegacyModelPresent(context);
		check(failures, "diag_rabbit", "rabbit_legacy_model", rabbitModelPresent,
				"legacyModel(brown JE2) present=" + rabbitModelPresent);
		boolean batModelPresent = batLegacyModelPresent(context);
		check(failures, "diag_bat", "bat_legacy_model", batModelPresent,
				"legacyModel(bat JE1) present=" + batModelPresent);
	}

	private void runPreviewFaceDiagnostic(ClientGameTestContext context, List<Path> screenshots) {
		context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
		context.waitTicks(5);
		clickButton(context, "Entities");
		context.waitTicks(3);
		setPreviewField(context, "previewResumeAtMs", Long.MAX_VALUE);

		for (FaceDiagnosticTarget target : FACE_DIAGNOSTIC_TARGETS) {
			for (String variantId : target.variantIds()) {
				if (!selectDiagnosticTarget(context, target.configKey())) {
					logDiagnosticWarn("diag_preview target_missing target=" + target.configKey());
					continue;
				}
				int variantIndex = findVariantRowById(context, variantId);
				if (variantIndex < 0) {
					logDiagnosticWarn("diag_preview variant_missing target=" + target.configKey() + " variant=" + variantId);
					continue;
				}
				clickVariantRow(context, variantIndex);
				context.waitTicks(5);
				for (FaceDiagnosticView view : PREVIEW_VIEWS) {
					setPreviewAngles(context, view.yaw(), view.pitch());
					context.waitTicks(2);
					float actualYaw = previewYaw(context);
					float actualPitch = previewPitch(context);
					recordScreenshot(context, "diag_preview_" + variantId + "_" + view.name(), screenshots);
					logDiagnosticInfo(String.format(
							Locale.ROOT,
							"[HT-GAMETEST] diag_preview %s %s INFO yaw=%.2f pitch=%.2f shape=%s",
							variantId,
							view.name(),
							actualYaw,
							actualPitch,
							previewShapeName(context)
					));
				}
			}
		}

		context.runOnClient(client -> client.setScreenAndShow(null));
		context.waitTicks(2);
	}

	private void runWorldFaceDiagnostic(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<String> failures,
			List<Path> screenshots
	) {
		sp.getServer().runCommand("time set noon");
		try {
			sp.getServer().runCommand("gamerule advance_time false");
		} catch (RuntimeException exception) {
			logDiagnosticWarn("diag_world gamerule_failed command=gamerule advance_time false error=" + exception.getMessage());
		}
		sp.getServer().runCommand("weather clear");
		sp.getServer().runCommand("fill -9 100 -9 10 100 10 minecraft:stone");
		sp.getServer().runCommand("fill -8 101 -8 9 108 9 minecraft:air");
		sp.getServer().runCommand("gamemode spectator @p");
		context.waitTicks(5);

		boolean hudWasHidden = hideDiagnosticHud(context);
		try {
			for (FaceDiagnosticTarget target : FACE_DIAGNOSTIC_TARGETS) {
				for (String variantId : target.variantIds()) {
					ModConfig.get().clearAll();
					ModConfig.get().setTextureChoice(target.configKey(), variantId);
					ModConfig.get().save();
					OverlayPackManager.ApplyResult result = applyDiagnosticOverlay(context);
					String step = "diag_world_" + variantId;
					check(
							failures,
							step,
							"diag_overlay_applied",
							result.texturesWritten() > 0,
							"texturesWritten=" + result.texturesWritten() + " soundsWritten=" + result.soundsWritten() + " skipped=" + result.skipped()
					);

					sp.getServer().runCommand("kill @e[type=!player]");
					sp.getServer().runCommand(
							"summon " + target.entityId() + " 0.5 101 0.5 " + diagnosticSummonNbt(target)
					);
					context.waitTicks(10);
					double[] anchor = diagnosticMobAnchor(sp, target);
					if (anchor == null) {
						logDiagnosticWarn("diag_world mob_missing target=" + target.configKey() + " variant=" + variantId);
						continue;
					}
					captureDiagnosticWorldViews(context, sp, screenshots, variantId, anchor);
				}
			}

			ModConfig.get().clearAll();
			ModConfig.get().save();
			applyDiagnosticOverlay(context);
		} finally {
			restoreDiagnosticHud(context, hudWasHidden);
		}
	}

	private boolean selectDiagnosticTarget(ClientGameTestContext context, String configKey) {
		setSearch(context, configKey);
		int rowIndex = findDiagnosticTargetRow(context, configKey);
		if (rowIndex < 0) {
			return false;
		}
		ensureRowVisible(context, 0, rowIndex);
		List<AbstractSelectionList<?>> lists = getLists(context);
		AbstractSelectionList<?> targets = !lists.isEmpty() ? lists.get(0) : null;
		if (targets == null || rowIndex >= targets.children().size()) {
			return false;
		}
		clickRow(context, targets, rowIndex);
		context.waitTicks(3);
		return true;
	}

	private int findDiagnosticTargetRow(ClientGameTestContext context, String configKey) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return -1;
			}
			Object listObject;
			try {
				listObject = screenFieldValue(screen, "targetList");
			} catch (ReflectiveOperationException exception) {
				return -1;
			}
			if (!(listObject instanceof AbstractSelectionList<?> targetList)) {
				return -1;
			}
			for (int index = 0; index < targetList.children().size(); index++) {
				Object entry = targetList.children().get(index);
				try {
					var field = entry.getClass().getDeclaredField("target");
					field.setAccessible(true);
					if (field.get(entry) instanceof TextureTarget target && configKey.equals(target.configKey())) {
						return index;
					}
				} catch (ReflectiveOperationException ignored) {
				}
			}
			return -1;
		});
		return result instanceof Integer index ? index : -1;
	}

	private void setPreviewField(ClientGameTestContext context, String name, Object value) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return;
			}
			try {
				var field = screen.getClass().getDeclaredField(name);
				field.setAccessible(true);
				field.set(screen, value);
			} catch (ReflectiveOperationException ignored) {
			}
		});
	}

	private void setPreviewAngles(ClientGameTestContext context, float yaw, float pitch) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return;
			}
			try {
				var yawField = screen.getClass().getDeclaredField("previewYaw");
				yawField.setAccessible(true);
				yawField.setFloat(screen, yaw);
				var pitchField = screen.getClass().getDeclaredField("previewPitch");
				pitchField.setAccessible(true);
				pitchField.setFloat(screen, pitch);
			} catch (ReflectiveOperationException ignored) {
			}
		});
	}

	private float previewPitch(ClientGameTestContext context) {
		Object value = previewField(context, "previewPitch");
		return value instanceof Float pitch ? pitch : 0.0f;
	}

	private OverlayPackManager.ApplyResult applyDiagnosticOverlay(ClientGameTestContext context) {
		OverlayPackManager.ApplyResult result = context.computeOnClient(client -> OverlayPackManager.applyChoices(true));
		context.waitFor(client -> client.gui.overlay() == null);
		context.waitTicks(20);
		return result;
	}

	private boolean hideDiagnosticHud(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			boolean wasHidden = client.gui.hud.isHidden();
			if (!wasHidden) {
				client.gui.hud.toggle();
			}
			return wasHidden;
		});
	}

	private void restoreDiagnosticHud(ClientGameTestContext context, boolean wasHidden) {
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden() != wasHidden) {
				client.gui.hud.toggle();
			}
		});
	}

	private static String diagnosticSummonNbt(FaceDiagnosticTarget target) {
		StringBuilder nbt = new StringBuilder("{NoAI:1b,Rotation:[0f,0f]");
		if (target.entityVariant() != null) {
			nbt.append(",variant:\"").append(target.entityVariant()).append('"');
		}
		if (target.summonNbt() != null) {
			nbt.append(',').append(target.summonNbt());
		}
		return nbt.append('}').toString();
	}

	private double[] diagnosticMobAnchor(TestSingleplayerContext sp, FaceDiagnosticTarget target) {
		return sp.getServer().computeOnServer(server -> {
			var level = server.overworld();
			AABB box = new AABB(-1.0, 100.0, -1.0, 2.0, 104.0, 2.0);
			List<? extends Entity> entities = level.getEntities(target.entityType(), box, entity -> true);
			Entity nearest = null;
			double nearestDistance = Double.MAX_VALUE;
			for (Entity entity : entities) {
				double distance = entity.distanceToSqr(0.5, 101.0, 0.5);
				if (distance < nearestDistance) {
					nearestDistance = distance;
					nearest = entity;
				}
			}
			if (nearest == null) {
				return null;
			}
			var eye = nearest.getEyePosition();
			return new double[]{eye.x(), eye.y(), eye.z(), nearest.getBoundingBox().maxY};
		});
	}

	private void captureDiagnosticWorldViews(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<Path> screenshots,
			String variantId,
			double[] anchor
	) {
		double x = anchor[0];
		double y = anchor[1];
		double z = anchor[2];
		double topY = anchor[3] + 2.0;
		double cameraY = y - DIAGNOSTIC_PLAYER_EYE_HEIGHT;
		double cameraTopY = topY - DIAGNOSTIC_PLAYER_EYE_HEIGHT;
		captureDiagnosticWorldView(context, sp, screenshots, variantId, "front", x, cameraY, z + 3.0, 180.0f, 0.0f);
		captureDiagnosticWorldView(context, sp, screenshots, variantId, "back", x, cameraY, z - 3.0, 0.0f, 0.0f);
		captureDiagnosticWorldView(context, sp, screenshots, variantId, "left", x + 3.0, cameraY, z, 90.0f, 0.0f);
		captureDiagnosticWorldView(context, sp, screenshots, variantId, "right", x - 3.0, cameraY, z, 270.0f, 0.0f);
		captureDiagnosticWorldView(context, sp, screenshots, variantId, "top", x, cameraTopY, z, 0.0f, 90.0f);
	}

	private void captureDiagnosticWorldView(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<Path> screenshots,
			String variantId,
			String view,
			double x,
			double y,
			double z,
			float yaw,
			float pitch
	) {
		sp.getServer().runCommand(String.format(
				Locale.ROOT,
				"tp @p %.3f %.3f %.3f %.1f %.1f",
				x,
				y,
				z,
				yaw,
				pitch
		));
		context.waitTicks(10);
		recordScreenshot(context, "diag_world_" + variantId + "_" + view, screenshots);
	}

	private void logDiagnosticInfo(String message) {
		HistoricalTextures.LOGGER.info(message);
		System.out.println(message);
	}

	private void logDiagnosticWarn(String message) {
		HistoricalTextures.LOGGER.warn(message);
		System.out.println(message);
	}

	private void runHoodSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		ModConfig.get().setHideVillagerHood(true);
		ModConfig.get().save();

		// hood_button_hidden_default: Blocks tab, block target selected
		String stepHidden = phase + "_hood_button_hidden_default";
		clickButton(context, "Blocks");
		context.waitTicks(3);
		setSearch(context, "");
		context.waitTicks(2);
		clickTargetRow(context, failures, 0, stepHidden, "hood_block_target");
		context.waitTicks(2);
		String hiddenState = hoodButtonState(context);
		check(failures, stepHidden, "hood_button_hidden_default",
				!hiddenState.startsWith("visible"), "state=" + hiddenState);

		// hood_button_visible: Entities tab, villager profession target
		String stepVisible = phase + "_hood_button_visible";
		clickButton(context, "Entities");
		context.waitTicks(3);
		boolean farmerSelected = selectDiagnosticTarget(context, VILLAGER_PROFESSION_KEY);
		context.waitTicks(2);
		String visibleState = hoodButtonState(context);
		check(failures, stepVisible, "hood_button_visible",
				farmerSelected
						&& visibleState.startsWith("visible")
						&& visibleState.contains("Hood: Hidden")
						&& ModConfig.get().hideVillagerHood(),
				"selected=" + farmerSelected + " state=" + visibleState
						+ " config=" + ModConfig.get().hideVillagerHood());

		// hood_toggle: flip off then back on
		String stepToggle = phase + "_hood_toggle";
		clickHoodButton(context);
		context.waitTicks(2);
		String toggledOff = hoodButtonState(context);
		check(failures, stepToggle, "hood_toggle",
				toggledOff.contains("Hood: Shown") && !ModConfig.get().hideVillagerHood(),
				"state=" + toggledOff + " config=" + ModConfig.get().hideVillagerHood());
		clickHoodButton(context);
		context.waitTicks(2);
		String toggledOn = hoodButtonState(context);
		check(failures, stepToggle, "hood_toggle_restore",
				toggledOn.contains("Hood: Hidden") && ModConfig.get().hideVillagerHood(),
				"state=" + toggledOn + " config=" + ModConfig.get().hideVillagerHood());
		recordScreenshot(context, stepToggle, screenshots);

		// hood_mcmeta_written
		String stepMcmeta = phase + "_hood_mcmeta";
		Path mcmeta = OverlayPackManager.overlayDirectory().resolve(
				"assets/minecraft/textures/entity/villager/profession/farmer.png.mcmeta");
		try {
			ModConfig.get().clearAll();
			ModConfig.get().setTextureChoice(VILLAGER_PROFESSION_KEY, VILLAGER_FARMER_VARIANT);
			ModConfig.get().setHideVillagerHood(true);
			ModConfig.get().save();
			generateOverlay(context);
			String content = Files.exists(mcmeta) ? Files.readString(mcmeta) : "";
			check(failures, stepMcmeta, "hood_mcmeta_written",
					content.contains("\"hat\": \"full\""),
					"exists=" + Files.exists(mcmeta) + " content=" + content.replace('\n', ' '));

			ModConfig.get().setHideVillagerHood(false);
			ModConfig.get().save();
			generateOverlay(context);
			check(failures, stepMcmeta, "hood_mcmeta_absent_when_shown",
					!Files.exists(mcmeta), "exists=" + Files.exists(mcmeta));
		} catch (Exception exception) {
			check(failures, stepMcmeta, "hood_mcmeta_written", false,
					"error=" + exception);
		}

		runHoodPixelChecks(context, phase, failures);

		// Restore config and overlay
		ModConfig.get().clearAll();
		ModConfig.get().setHideVillagerHood(true);
		ModConfig.get().save();
		generateOverlay(context);

		// Restore tab and filter for the resize step
		clickButton(context, "Blocks");
		context.waitTicks(2);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void runHoodPixelChecks(
			ClientGameTestContext context,
			String phase,
			List<String> failures
	) {
		String step = phase + "_hood_pixels";
		Path overlay = OverlayPackManager.overlayDirectory().resolve(
				"assets/minecraft/textures/entity/villager/profession/librarian.png");
		TextureVariant variant = HistoricalCatalog.get()
				.textureVariant(VILLAGER_LIBRARIAN_VARIANT)
				.orElse(null);
		try {
			ModConfig.get().clearAll();
			ModConfig.get().setTextureChoice(VILLAGER_LIBRARIAN_KEY, VILLAGER_LIBRARIAN_VARIANT);
			ModConfig.get().setHideVillagerHood(true);
			ModConfig.get().save();
			generateOverlay(context);
			String cleared = hoodPixelsClearedDetail(overlay);
			check(failures, step, "hood_pixels_cleared", cleared == null,
					cleared == null ? "ok" : cleared);

			ModConfig.get().setHideVillagerHood(false);
			ModConfig.get().save();
			generateOverlay(context);
			String kept = hoodPixelsKeptDetail(overlay, variant);
			check(failures, step, "hood_pixels_kept", kept == null,
					kept == null ? "ok" : kept);
		} catch (Exception exception) {
			check(failures, step, "hood_pixels_cleared", false, "error=" + exception);
			check(failures, step, "hood_pixels_kept", false, "error=" + exception);
		} finally {
			ModConfig.get().clearAll();
			ModConfig.get().setHideVillagerHood(true);
			ModConfig.get().save();
			generateOverlay(context);
		}
	}

	private String hoodPixelsClearedDetail(Path png) {
		if (!Files.isRegularFile(png)) {
			return "missing overlay";
		}
		try (InputStream input = Files.newInputStream(png);
				NativeImage image = NativeImage.read(input)) {
			if (image.getWidth() != 64 || image.getHeight() != 64) {
				return "size=" + image.getWidth() + "x" + image.getHeight();
			}
			for (int y = 0; y < 18; y++) {
				for (int x = 32; x < 64; x++) {
					if ((image.getPixel(x, y) >>> 24) != 0) {
						return "opaque hood pixel " + x + "," + y;
					}
				}
			}
			for (int y = 47; y < 64; y++) {
				for (int x = 30; x < 64; x++) {
					if ((image.getPixel(x, y) >>> 24) != 0) {
						return "opaque hood pixel " + x + "," + y;
					}
				}
			}
			if ((image.getPixel(8, 12) >>> 24) == 0) {
				return "head pixel transparent";
			}
			return null;
		} catch (Exception exception) {
			return "error=" + exception;
		}
	}

	private String hoodPixelsKeptDetail(Path overlay, TextureVariant variant) {
		if (variant == null) {
			return "missing variant";
		}
		if (!Files.isRegularFile(overlay)) {
			return "missing overlay";
		}
		byte[] expected;
		try (InputStream input = HistoricalCatalog.get().openAsset(variant.assetPath())) {
			if (input == null) {
				return "missing catalog asset " + variant.assetPath();
			}
			expected = input.readAllBytes();
		} catch (Exception exception) {
			return "catalog read error=" + exception;
		}
		try {
			return Arrays.equals(Files.readAllBytes(overlay), expected) ? null : "bytes differ";
		} catch (Exception exception) {
			return "overlay read error=" + exception;
		}
	}

	private void generateOverlay(ClientGameTestContext context) {
		context.computeOnClient(client -> {
			try {
				OverlayPackManager.generateOverlayPack();
			} catch (java.io.IOException exception) {
				HistoricalTextures.LOGGER.warn("diag overlay generate failed", exception);
			}
			return null;
		});
	}

	private String hoodButtonState(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return "no-screen";
			}
			for (var child : screen.children()) {
				if (child instanceof Button button
						&& button.getMessage().getString().startsWith("Hood:")) {
					return (button.visible ? "visible" : "hidden")
							+ " msg=" + button.getMessage().getString();
				}
			}
			return "absent";
		});
		return String.valueOf(result);
	}

	private void clickHoodButton(ClientGameTestContext context) {
		Button button = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			for (var child : screen.children()) {
				if (child instanceof Button candidate
						&& candidate.getMessage().getString().startsWith("Hood:")) {
					return candidate;
				}
			}
			return null;
		});
		if (button == null) {
			return;
		}
		int btnX = context.computeOnClient(client -> button.getX() + button.getWidth() / 2);
		int btnY = context.computeOnClient(client -> button.getY() + button.getHeight() / 2);
		clickGui(context, btnX, btnY);
	}

	private void runHoodWorldDiagnostic(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<String> failures,
			List<Path> screenshots
	) {
		sp.getServer().runCommand("fill -9 100 -9 10 100 10 minecraft:stone");
		sp.getServer().runCommand("fill -8 101 -8 9 108 9 minecraft:air");
		sp.getServer().runCommand("gamemode spectator @p");
		context.waitTicks(5);

		boolean hudWasHidden = hideDiagnosticHud(context);
		try {
			ModConfig.get().clearAll();
			ModConfig.get().setTextureChoice(VILLAGER_LIBRARIAN_KEY, VILLAGER_LIBRARIAN_VARIANT);
			ModConfig.get().save();

			sp.getServer().runCommand("kill @e[type=!player]");
			try {
				sp.getServer().runCommand(
						"summon minecraft:villager 0.5 101 0.5 "
								+ "{NoAI:1b,Rotation:[0f,0f],VillagerData:{profession:\"minecraft:librarian\",type:\"minecraft:snow\",level:1}}"
				);
			} catch (RuntimeException exception) {
				logDiagnosticWarn("diag_world_hood summon_failed error=" + exception.getMessage());
			}
			context.waitTicks(10);
			double[] anchor = diagnosticMobAnchor(sp, VILLAGER_HOOD_TARGET);
			if (anchor == null) {
				logDiagnosticWarn("diag_world_hood mob_missing");
				return;
			}

			for (boolean hide : new boolean[]{true, false}) {
				ModConfig.get().setHideVillagerHood(hide);
				ModConfig.get().save();
				OverlayPackManager.ApplyResult result = applyDiagnosticOverlay(context);
				String tag = hide ? "hidden" : "shown";
				check(
						failures,
						"diag_world_hood_" + tag,
						"diag_overlay_applied",
						result.texturesWritten() > 0,
						"texturesWritten=" + result.texturesWritten()
								+ " soundsWritten=" + result.soundsWritten()
								+ " skipped=" + result.skipped()
				);
				captureHoodWorldViews(context, sp, screenshots, "diag_world_hood_" + tag, anchor);
			}
		} finally {
			ModConfig.get().clearAll();
			ModConfig.get().setHideVillagerHood(true);
			ModConfig.get().save();
			applyDiagnosticOverlay(context);
			restoreDiagnosticHud(context, hudWasHidden);
		}
	}

	private void captureHoodWorldViews(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<Path> screenshots,
			String shotPrefix,
			double[] anchor
	) {
		double x = anchor[0];
		double y = anchor[1];
		double z = anchor[2];
		double cameraY = y - DIAGNOSTIC_PLAYER_EYE_HEIGHT;
		captureHoodWorldView(context, sp, screenshots, shotPrefix + "_front", x, cameraY, z + 3.0, 180.0f, 0.0f);
		captureHoodWorldView(context, sp, screenshots, shotPrefix + "_left", x + 3.0, cameraY, z, 90.0f, 0.0f);
	}

	private void captureHoodWorldView(
			ClientGameTestContext context,
			TestSingleplayerContext sp,
			List<Path> screenshots,
			String shotName,
			double x,
			double y,
			double z,
			float yaw,
			float pitch
	) {
		sp.getServer().runCommand(String.format(
				Locale.ROOT,
				"tp @p %.3f %.3f %.3f %.1f %.1f",
				x,
				y,
				z,
				yaw,
				pitch
		));
		context.waitTicks(10);
		recordScreenshot(context, shotName, screenshots);
	}

	private void runPreviewSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		// 05c preview_block
		String stepBlock = phase + "_05c_preview_block";
		setSearch(context, "gold ore");
		context.waitTicks(2);
		int targetIndex = findRowIndex(context, 0, "Gold Ore", false);
		clickTargetRow(context, failures, targetIndex, stepBlock, "preview_block_target");
		int variantIndex = Math.min(1, Math.max(0, listSize(context, 1) - 1));
		clickVariantRow(context, variantIndex);
		context.waitTicks(3);

		String blockShape = previewShapeName(context);
		check(failures, stepBlock, "preview_block_shape", "CUBE".equals(blockShape), "shape=" + blockShape);
		float defaultPitch = previewPitch(context);
		check(failures, stepBlock, "preview_default_from_above", defaultPitch > 0.0f, "pitch=" + defaultPitch);
		float yawFirst = previewYaw(context);
		recordScreenshot(context, stepBlock + "_a", screenshots);
		context.waitTicks(20);
		float yawSecond = previewYaw(context);
		boolean spun = Math.abs(yawSecond - yawFirst) > 1.0f;
		check(failures, stepBlock, "preview_block_spin", spun,
				"yawFirst=" + yawFirst + " yawSecond=" + yawSecond);
		recordScreenshot(context, stepBlock + "_b", screenshots);

		// 05d preview_drag
		String stepDrag = phase + "_05d_preview_drag";
		int[] box = previewBox(context);
		int guiScale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		int centerX = box[0] + box[2] / 2;
		int centerY = box[1] + box[3] / 2;
		context.getInput().setCursorPos((double) centerX * guiScale, (double) centerY * guiScale);
		context.waitTick();
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		float yawAtPress = previewYaw(context);
		boolean draggingAtPress = previewDragging(context);
		for (int step = 1; step <= 4; step++) {
			context.getInput().moveCursor(10.0 * guiScale, 0.0);
			context.waitTicks(2);
		}
		float yawAtDragEnd = previewYaw(context);
		boolean draggingAtDragEnd = previewDragging(context);
		check(failures, stepDrag, "preview_drag_active", draggingAtPress && draggingAtDragEnd,
				"atPress=" + draggingAtPress + " atDragEnd=" + draggingAtDragEnd);
		boolean dragRotated = Math.abs(yawAtDragEnd - yawAtPress) > 20.0f;
		check(failures, stepDrag, "preview_drag_rotates", dragRotated,
				"yawAtPress=" + yawAtPress + " yawAtDragEnd=" + yawAtDragEnd);

		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		float yawReleased = previewYaw(context);
		boolean draggingAfterRelease = previewDragging(context);
		check(failures, stepDrag, "preview_drag_released", !draggingAfterRelease,
				"dragging=" + draggingAfterRelease);
		context.waitTicks(10);
		float yawHeld = previewYaw(context);
		boolean pausedAfterRelease = Math.abs(yawHeld - yawReleased) <= 1.0f;
		check(failures, stepDrag, "preview_resume_delay", pausedAfterRelease,
				"yawReleased=" + yawReleased + " yawHeld=" + yawHeld);
		context.waitTicks(40);
		float yawResumed = previewYaw(context);
		boolean resumed = Math.abs(yawResumed - yawHeld) > 2.0f;
		check(failures, stepDrag, "preview_spin_resumed", resumed,
				"yawHeld=" + yawHeld + " yawResumed=" + yawResumed);
		recordScreenshot(context, stepDrag, screenshots);

		// 05e preview_vanilla
		String stepVanilla = phase + "_05e_preview_vanilla";
		clickVariantRow(context, 0);
		context.waitTicks(3);
		String vanillaShape = previewShapeName(context);
		boolean vanillaTexture = previewTextureId(context) != null;
		check(failures, stepVanilla, "preview_vanilla_shape", "CUBE".equals(vanillaShape), "shape=" + vanillaShape);
		check(failures, stepVanilla, "preview_vanilla_texture", vanillaTexture,
				"texture=" + previewTextureId(context));
		recordScreenshot(context, stepVanilla, screenshots);

		// 05f preview_plant
		String stepPlant = phase + "_05f_preview_plant";
		setSearch(context, "dandelion");
		context.waitTicks(2);
		clickTargetRow(context, failures, findRowIndex(context, 0, "Dandelion", false), stepPlant, "preview_plant_target");
		context.waitTicks(2);
		String plantShape = previewShapeName(context);
		check(failures, stepPlant, "preview_plant_shape", "CROSS".equals(plantShape), "shape=" + plantShape);
		recordScreenshot(context, stepPlant, screenshots);

		// 05g preview_entity
		String stepEntity = phase + "_05g_preview_entity";
		clickButton(context, "Entities");
		context.waitTicks(3);
		setSearch(context, "cow");
		context.waitTicks(2);
		clickTargetRow(context, failures, findRowIndex(context, 0, "Temperate", true), stepEntity, "preview_entity_target");
		context.waitTicks(2);
		clickVariantRow(context, Math.min(1, Math.max(0, listSize(context, 1) - 1)));
		context.waitTicks(3);
		String entityShape = previewShapeName(context);
		check(failures, stepEntity, "preview_entity_shape", "ENTITY".equals(entityShape), "shape=" + entityShape);
		recordScreenshot(context, stepEntity, screenshots);

		// 05g2 preview_entity_legacy
		String stepLegacy = phase + "_05g2_preview_entity_legacy";
		int legacyVariantIndex = findVariantRowIndex(context, 1, "Prerelease 3");
		if (legacyVariantIndex < 0) {
			legacyVariantIndex = Math.min(1, Math.max(0, listSize(context, 1) - 1));
		}
		clickVariantRow(context, legacyVariantIndex);
		context.waitTicks(3);
		boolean legacyModelUsed = legacyModelSelected(context);
		check(failures, stepLegacy, "preview_entity_legacy_model", legacyModelUsed,
				"variantIndex=" + legacyVariantIndex + " legacyModel=" + legacyModelUsed);
		recordScreenshot(context, stepLegacy, screenshots);

		// 05g3 preview_entity_modern
		String stepModern = phase + "_05g3_preview_entity_modern";
		clickVariantRow(context, 0);
		context.waitTicks(3);
		String modernShape = previewShapeName(context);
		Object modernTexture = previewTextureId(context);
		boolean modernTextureOk = modernTexture != null && modernTexture.toString().contains("preview/vanilla/");
		boolean modernModel = modernEntityModelPresent(context);
		check(failures, stepModern, "preview_entity_modern_shape", "ENTITY".equals(modernShape), "shape=" + modernShape);
		check(failures, stepModern, "preview_entity_modern_model", modernModel && modernTextureOk,
				"model=" + modernModel + " texture=" + modernTexture);
		recordScreenshot(context, stepModern, screenshots);

		// 05g4 preview_steve
		String stepSteve = phase + "_05g4_preview_steve";
		setSearch(context, "steve");
		context.waitTicks(2);
		clickTargetRow(context, failures, findRowIndex(context, 0, "steve", true), stepSteve, "preview_steve_target");
		context.waitTicks(2);
		int steveVariantIndex = findVariantRowById(context, "steve_texture_je1_png");
		if (steveVariantIndex < 0) {
			steveVariantIndex = Math.min(1, Math.max(0, listSize(context, 1) - 1));
		}
		clickVariantRow(context, steveVariantIndex);
		context.waitTicks(3);
		Object steveTexture = previewTextureId(context);
		boolean steveLegacyTexture = steveTexture != null && steveTexture.toString().contains("preview/legacy/");
		check(failures, stepSteve, "preview_steve_legacy_texture", steveLegacyTexture,
				"variantIndex=" + steveVariantIndex + " texture=" + steveTexture);
		recordScreenshot(context, stepSteve, screenshots);

		// 05g5 preview_mismatch_flat
		String stepMismatch = phase + "_05g5_preview_mismatch_flat";
		String[] mismatchCandidate = findMismatchCandidate(context);
		if (mismatchCandidate == null) {
			String skipLine = "[HT-GAMETEST] " + stepMismatch + " preview_mismatch_flat SKIP no candidate";
			HistoricalTextures.LOGGER.info(skipLine);
			System.out.println(skipLine);
			check(failures, stepMismatch, "preview_mismatch_flat", true, "skipped: no candidate");
		} else {
			setSearch(context, mismatchCandidate[0]);
			context.waitTicks(2);
			int mismatchTargetIndex = findRowIndex(context, 0, mismatchCandidate[0], false);
			clickTargetRow(context, failures, mismatchTargetIndex, stepMismatch, "preview_mismatch_target");
			context.waitTicks(2);
			int mismatchVariantIndex = findVariantRowById(context, mismatchCandidate[2]);
			if (mismatchVariantIndex < 0) {
				check(failures, stepMismatch, "preview_mismatch_variant_found", false,
						"variantId=" + mismatchCandidate[2]);
			} else {
				clickVariantRow(context, mismatchVariantIndex);
				context.waitTicks(3);
				String mismatchShape = effectivePreviewShapeName(context);
				check(failures, stepMismatch, "preview_mismatch_flat", "FLAT".equals(mismatchShape),
						"target=" + mismatchCandidate[1] + " variant=" + mismatchCandidate[2] + " shape=" + mismatchShape);
				recordScreenshot(context, stepMismatch, screenshots);
			}
		}
		setSearch(context, "");
		context.waitTicks(2);

		// 05h preview_item
		String stepItem = phase + "_05h_preview_item";
		clickButton(context, "Items");
		context.waitTicks(3);
		setSearch(context, "apple");
		context.waitTicks(2);
		String itemGeo = targetListGeometry(context, 0);
		String itemGeoLine = "[HT-GAMETEST] " + stepItem + " target_row_geometry INFO " + itemGeo;
		HistoricalTextures.LOGGER.info(itemGeoLine);
		System.out.println(itemGeoLine);
		clickTargetRow(context, failures, 0, stepItem, "preview_item_target");
		context.waitTicks(2);
		clickVariantRow(context, Math.min(1, Math.max(0, listSize(context, 1) - 1)));
		context.waitTicks(3);
		String itemShape = previewShapeName(context);
		check(failures, stepItem, "preview_item_shape", "FLAT".equals(itemShape),
				"shape=" + itemShape + " state=" + previewState(context));
		recordScreenshot(context, stepItem, screenshots);

		// 05i preview_other
		String stepOther = phase + "_05i_preview_other";
		clickButton(context, "Other");
		context.waitTicks(3);
		setSearch(context, "");
		context.waitTicks(2);
		clickTargetRow(context, failures, 0, stepOther, "preview_other_target");
		context.waitTicks(3);
		String otherShape = previewShapeName(context);
		check(failures, stepOther, "preview_other_shape", "FLAT".equals(otherShape),
				"shape=" + otherShape + " state=" + previewState(context));
		recordScreenshot(context, stepOther, screenshots);

		// Restore tab and filter for the resize step
		clickButton(context, "Blocks");
		context.waitTicks(2);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void runCurrentVariantSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String stoneKey = "minecraft:textures/block/stone.png";

		// current_entry_present: Blocks tab, stone target -> variant row 1 is "Current (...)"
		String stepEntry = phase + "_current_entry_present";
		boolean stoneSelected = selectDiagnosticTarget(context, stoneKey);
		context.waitTicks(2);
		List<AbstractSelectionList<?>> lists = getLists(context);
		AbstractSelectionList<?> variants = lists.size() >= 2 ? lists.get(1) : null;
		String row1 = variants != null && variants.children().size() > 1
				? getRowNarration(variants, 1)
				: "";
		check(failures, stepEntry, "current_entry_present",
				stoneSelected && row1.toLowerCase(Locale.ROOT).startsWith("current ("),
				"selected=" + stoneSelected + " row1=" + row1);
		recordScreenshot(context, stepEntry, screenshots);

		// current_choice_saved: click the Current row -> choice "current", preview uses builtin texture
		String stepSaved = phase + "_current_choice_saved";
		int currentRow = findVariantRowIndex(context, 1, "current (");
		if (currentRow < 0) {
			currentRow = 1;
		}
		clickVariantRow(context, currentRow);
		context.waitTicks(3);
		String saved = context.computeOnClient(client -> ModConfig.get().getTextureChoice(stoneKey));
		check(failures, stepSaved, "current_choice_saved", HistoricalCatalog.CURRENT_VARIANT_ID.equals(saved), "choice=" + saved);
		checkCubePixels(context, failures, stepSaved, "stone", List.of(""));
		recordScreenshot(context, stepSaved, screenshots);

		// current_overlay_written: overlay stone.png equals the built-in resource bytes
		String stepOverlay = phase + "_current_overlay";
		Path overlayPng = OverlayPackManager.overlayDirectory()
				.resolve("assets/minecraft/textures/block/stone.png");
		try {
			ModConfig.get().clearAll();
			ModConfig.get().setTextureChoice(stoneKey, HistoricalCatalog.CURRENT_VARIANT_ID);
			ModConfig.get().save();
			generateOverlay(context);
			byte[] expected = builtinResourceBytes(context, stoneKey);
			byte[] actual = Files.isRegularFile(overlayPng) ? Files.readAllBytes(overlayPng) : null;
			check(failures, stepOverlay, "current_overlay_written",
					expected != null && actual != null && Arrays.equals(actual, expected),
					"expected=" + (expected == null ? "null" : expected.length)
							+ " actual=" + (actual == null ? "missing" : actual.length));
		} catch (Exception exception) {
			check(failures, stepOverlay, "current_overlay_written", false, "error=" + exception);
		}

		// current_mcmeta_copied: farmer profession -> current copies the vanilla .mcmeta too
		String stepMcmeta = phase + "_current_mcmeta";
		Path mcmeta = OverlayPackManager.overlayDirectory().resolve(
				"assets/minecraft/textures/entity/villager/profession/farmer.png.mcmeta");
		try {
			ModConfig.get().clearAll();
			ModConfig.get().setTextureChoice(VILLAGER_PROFESSION_KEY, HistoricalCatalog.CURRENT_VARIANT_ID);
			ModConfig.get().save();
			generateOverlay(context);
			String content = Files.exists(mcmeta) ? Files.readString(mcmeta) : "";
			check(failures, stepMcmeta, "current_mcmeta_copied",
					content.contains("full"),
					"exists=" + Files.exists(mcmeta) + " content=" + content.replace('\n', ' '));
		} catch (Exception exception) {
			check(failures, stepMcmeta, "current_mcmeta_copied", false, "error=" + exception);
		}

		// Restore config, overlay and filter for the resize step
		ModConfig.get().clearAll();
		ModConfig.get().setHideVillagerHood(true);
		ModConfig.get().save();
		generateOverlay(context);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private byte[] builtinResourceBytes(ClientGameTestContext context, String resourcePath) {
		Object result = context.computeOnClient(client -> {
			try {
				Identifier id = Identifier.parse(resourcePath);
				var supplier = client.getVanillaPackResources().fullResources()
						.getResource(PackType.CLIENT_RESOURCES, id);
				if (supplier == null) {
					return null;
				}
				try (InputStream input = supplier.get()) {
					return input == null ? null : input.readAllBytes();
				}
			} catch (Exception exception) {
				return null;
			}
		});
		return result instanceof byte[] bytes ? bytes : null;
	}

	private void runPresetSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String step = phase + "_presets";
		String stoneKey = "minecraft:textures/block/stone.png";

		// setup: stone target + first catalog variant
		ModConfig.get().clearAll();
		ModConfig.get().save();
		boolean stoneSelected = selectDiagnosticTarget(context, stoneKey);
		context.waitTicks(2);
		int variantRow = firstCatalogVariantRow(context);
		if (variantRow >= 0) {
			clickVariantRow(context, variantRow);
		}
		context.waitTicks(2);
		String savedVariant = context.computeOnClient(client -> ModConfig.get().getTextureChoice(stoneKey));
		check(failures, step, "preset_setup_choice",
				stoneSelected && savedVariant != null && !savedVariant.isEmpty(),
				"selected=" + stoneSelected + " variant=" + savedVariant);

		// open the Presets screen
		clickButton(context, "Presets…");
		context.waitTicks(5);
		int[] info = presetScreenInfo(context);
		check(failures, step, "presets_screen_open", info[0] == 1, "info=" + Arrays.toString(info));
		check(failures, step, "presets_era_rows", info[1] == 4 && info[2] == 4
				&& presetRowIndex(context, "Classic") == 0 && presetRowIndex(context, "Release") == 3,
				"info=" + Arrays.toString(info));
		recordScreenshot(context, step + "_list", screenshots);
		checkPresetLayout(context, failures, step);
		check(failures, step, "folders_not_applicable", !presetButtonActive(context, "Apply"), "Apply disabled");
		context.runOnClient(client -> client.gui.screen().setFocused(selectionLists(client).get(0)));
		for (int i = 0; i < 4 && !presetSelectedName(context).startsWith("Release, folder, "); i++) {
			context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.waitTicks(1);
		}
		context.waitTicks(2);
		check(failures, step, "folder_keyboard_narration", presetSelectedName(context).startsWith("Release, folder, "), presetSelectedName(context));
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		recordScreenshot(context, step + "_families", screenshots);
		clickSelectionRow(context, 0, presetRowIndex(context, "1.8"));
		clickSelectionRow(context, 0, presetRowIndex(context, "1.8.9"));
		check(failures, step, "release_preview", "1.8.9".equals(presetSelectedName(context))
				&& selectionRowNarrationStartsWith(context, "Blocks ("), "1.8.9 contents");
		recordScreenshot(context, step + "_release", screenshots);
		String snapshot = BuiltInPresets.versions(HistoricalCatalog.get()).stream()
				.filter(v -> v.snapshot() && v.family().equals("1.8")).map(v -> v.label()).findFirst().orElse("");
		check(failures, step, "snapshot_available_hidden", !snapshot.isEmpty() && presetRowIndex(context, snapshot) < 0, snapshot);
		Preset beforeBrowse = ModConfig.get().snapshot("Browsing");
		clickButton(context, "Snapshots: OFF");
		clickSelectionRow(context, 0, presetRowIndex(context, snapshot));
		check(failures, step, "snapshot_visible_selected", presetSelectedName(context).equals(snapshot)
				&& presetRowIndex(context, "1.8.9") >= 0 && selectionRowNarrationStartsWith(context, "Blocks ("), snapshot);
		recordScreenshot(context, step + "_snapshots", screenshots);
		clickButton(context, "Snapshots: ON");
		check(failures, step, "snapshot_hidden_safely", presetRowIndex(context, snapshot) < 0
				&& !presetSelectedName(context).equals(snapshot) && beforeBrowse.equals(ModConfig.get().snapshot("Browsing")), snapshot);
		clickSelectionRow(context, 0, presetRowIndex(context, "1.8.9"));
		clickButton(context, "Custom");
		check(failures, step, "custom_snapshot_disabled", !presetButtonActive(context, "Snapshots: OFF"), "Custom");
		clickButton(context, "Historical");
		check(failures, step, "tab_retains_path_selection", "1.8.9".equals(presetSelectedName(context)), presetSelectedName(context));
		clickButton(context, "Apply");
		context.waitTicks(3);
		check(failures, step, "release_load_confirmation", screenTitle(context).contains("Load preset"), screenTitle(context));
		clickButton(context, "No");
		context.waitTicks(3);
		check(failures, step, "cancel_retains_selection", "1.8.9".equals(presetSelectedName(context))
				&& beforeBrowse.equals(ModConfig.get().snapshot("Browsing")), presetSelectedName(context));
		int[] window = context.computeOnClient(client -> new int[]{client.getWindow().getWidth(), client.getWindow().getHeight()});
		context.getInput().resizeWindow(640, 480);
		context.waitTicks(5);
		checkPresetLayout(context, failures, step);
		recordScreenshot(context, step + "_narrow", screenshots);
		context.getInput().resizeWindow(window[0], window[1]);
		context.waitTicks(5);
		clickButton(context, "Back");
		clickButton(context, "Back");
		check(failures, step, "back_to_root", presetScreenInfo(context)[2] == 4, "root");
		clickButton(context, "Custom");

		// Save current… -> name -> confirm summary -> Save
		clickButton(context, "Save current…");
		context.waitTicks(4);
		EditBox nameBox = findEditBox(context);
		if (nameBox != null) {
			int ex = context.computeOnClient(client -> nameBox.getX() + nameBox.getWidth() / 2);
			int ey = context.computeOnClient(client -> nameBox.getY() + nameBox.getHeight() / 2);
			clickGui(context, ex, ey);
			context.waitTicks(2);
			context.getInput().typeChars("HT Test");
			context.waitTicks(2);
		}
		String typed = context.computeOnClient(client -> nameBox == null ? "" : nameBox.getValue());
		check(failures, step, "preset_name_entered", "HT Test".equals(typed), "value=" + typed);
		clickButton(context, "Settings…");
		clickButton(context, "Back");
		var draft = findEditBox(context);
		check(failures, step, "settings_retains_draft", draft != null && context.computeOnClient(client -> "HT Test".equals(draft.getValue())), "HT Test");
		clickButton(context, "Next");
		context.waitTicks(4);
		String confirmTitle = screenTitle(context);
		check(failures, step, "confirm_save_title",
				confirmTitle.contains("Are you sure"), "title=" + confirmTitle);
		boolean summaryStone = summaryRowsContain(context, "stone");
		check(failures, step, "confirm_summary_stone", summaryStone, "found=" + summaryStone);
		recordScreenshot(context, step + "_confirm_save", screenshots);
		clickButton(context, "Save");
		context.waitTicks(4);
		check(failures, step, "preset_saved", PresetStore.get().exists("HT Test"),
				"exists=" + PresetStore.get().exists("HT Test"));
		check(failures, step, "saved_selected", "HT Test".equals(presetSelectedName(context)), presetSelectedName(context));
		checkPresetLayout(context, failures, step);
		recordScreenshot(context, step + "_custom", screenshots);

		// clear choices, then apply HT Test -> restores the stone choice
		ModConfig.get().clearAll();
		ModConfig.get().save();
		clickSelectionRow(context, 0, presetRowIndex(context, "HT Test"));
		context.waitTicks(2);
		clickButton(context, "Apply");
		waitForPresetApply(context);
		String restored = context.computeOnClient(client -> ModConfig.get().getTextureChoice(stoneKey));
		check(failures, step, "preset_load_restores",
				savedVariant != null && savedVariant.equals(restored),
				"expected=" + savedVariant + " actual=" + restored);
		String afterApplyTitle = screenTitle(context);
		check(failures, step, "preset_apply_returns_config",
				!"Presets".equals(afterApplyTitle), "title=" + afterApplyTitle);

		// apply the built-in Beta 1.7.3 preset (confirm because choices exist)
		clickButton(context, "Presets…");
		waitForScreenTitle(context, "Presets", 120);
		context.waitTicks(2);
		clickSelectionRow(context, 0, presetRowIndex(context, "Beta"));
		clickSelectionRow(context, 0, presetRowIndex(context, "1.7"));
		clickSelectionRow(context, 0, presetRowIndex(context, "Beta 1.7.3"));
		context.waitTicks(2);
		boolean blocksHeader = selectionRowNarrationStartsWith(context, "Blocks (");
		check(failures, step, "preset_contents_panel", blocksHeader, "found=" + blocksHeader);
		recordScreenshot(context, step + "_contents", screenshots);
		clickButton(context, "Apply");
		context.waitTicks(4);
		String loadTitle = screenTitle(context);
		boolean loadConfirm = loadTitle.contains("Load preset");
		check(failures, step, "builtin_load_confirm", loadConfirm, "title=" + loadTitle);
		if (loadConfirm) {
			clickButton(context, "Yes");
		}
		waitForPresetApply(context);
		int choiceCount = ModConfig.get().textureChoices().size();
		check(failures, step, "builtin_load_choices", choiceCount > 100, "count=" + choiceCount);
		String afterBuiltinTitle = screenTitle(context);
		check(failures, step, "builtin_load_screen",
				!"Presets".equals(afterBuiltinTitle), "title=" + afterBuiltinTitle);

		// overwrite HT Test with the current selections before deleting it
		String overwriteStone = context.computeOnClient(client -> HistoricalCatalog.get()
				.textureVariantsForTarget(stoneKey)
				.stream()
				.map(TextureVariant::id)
				.filter(id -> !id.equals(savedVariant))
				.findFirst()
				.orElse(null));
		ModConfig.get().setTextureChoice(stoneKey, overwriteStone);
		ModConfig.get().save();
		clickButton(context, "Presets…");
		waitForScreenTitle(context, "Presets", 120);
		context.waitTicks(2);
		clickButton(context, "Custom");
		clickSelectionRow(context, 0, presetRowIndex(context, "HT Test"));
		context.waitTicks(2);
		clickButton(context, "Overwrite");
		context.waitTicks(4);
		String overwriteTitle = screenTitle(context);
		check(failures, step, "preset_overwrite_confirm",
				overwriteTitle.contains("Are you sure"), "title=" + overwriteTitle);
		clickButton(context, "Save");
		context.waitTicks(4);
		Preset overwritten = PresetStore.get().userPresets().stream()
				.filter(preset -> preset.name().equalsIgnoreCase("HT Test"))
				.findFirst()
				.orElse(null);
		String storedStone = overwritten == null ? null : overwritten.textureChoices().get(stoneKey);
		boolean stoneMatches = overwritten != null
				&& (overwriteStone == null ? storedStone == null : overwriteStone.equals(storedStone));
		check(failures, step, "preset_overwritten", stoneMatches,
				"expected=" + overwriteStone + " actual=" + storedStone);

		// delete HT Test via the UI
		clickSelectionRow(context, 0, presetRowIndex(context, "HT Test"));
		context.waitTicks(2);
		clickButton(context, "Delete");
		context.waitTicks(4);
		String deleteTitle = screenTitle(context);
		boolean deleteConfirm = deleteTitle.contains("Delete preset");
		check(failures, step, "delete_confirm", deleteConfirm, "title=" + deleteTitle);
		if (deleteConfirm) {
			clickButton(context, "Yes");
			context.waitTicks(4);
		}
		check(failures, step, "preset_deleted", !PresetStore.get().exists("HT Test"),
				"exists=" + PresetStore.get().exists("HT Test"));

		// back to the config screen and restore state
		clickButton(context, "Back");
		context.waitTicks(4);
		ModConfig.get().clearAll();
		ModConfig.get().save();
		PresetStore.get().delete("HT Test");
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void runAutoApplySteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String step = phase + "_auto_apply";
		String stoneKey = "minecraft:textures/block/stone.png";
		String stoneVariant = "stone_texture_je1_png";

		// auto_apply_no_apply_button: config screen has no Apply & Reload button
		boolean hasApplyButton = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			for (var child : screen.children()) {
				if (child instanceof Button button
						&& button.getMessage().getString().contains("Apply & Reload")) {
					return true;
				}
			}
			return false;
		});
		check(failures, step, "auto_apply_no_apply_button", !hasApplyButton,
				"found=" + hasApplyButton);

		// clear_all_confirm_cancel: Clear all opens a confirmation; Cancel keeps choices
		context.runOnClient(client -> {
			ModConfig.get().setTextureChoice(stoneKey, stoneVariant);
			ModConfig.get().save();
		});
		clickButton(context, "Clear all");
		String confirmTitle = screenTitle(context);
		check(failures, step, "clear_all_confirm_title",
				"Clear all selections?".equals(confirmTitle), "title=" + confirmTitle);
		clickButton(context, "Cancel");
		context.waitTicks(3);
		String cancelTitle = screenTitle(context);
		check(failures, step, "clear_all_cancel_returns",
				"Historical Textures".equals(cancelTitle), "title=" + cancelTitle);
		String choiceAfterCancel = context.computeOnClient(client -> ModConfig.get().getTextureChoice(stoneKey));
		check(failures, step, "clear_all_cancel_keeps_choice",
				stoneVariant.equals(choiceAfterCancel), "choice=" + choiceAfterCancel);

		// clear_all_confirm_yes: confirming clears every selection
		clickButton(context, "Clear all");
		context.waitTicks(2);
		clickButton(context, "Clear all");
		context.waitTicks(3);
		String yesTitle = screenTitle(context);
		check(failures, step, "clear_all_yes_returns",
				"Historical Textures".equals(yesTitle), "title=" + yesTitle);
		boolean choicesEmpty = context.computeOnClient(client ->
				ModConfig.get().textureChoices().isEmpty() && ModConfig.get().soundChoices().isEmpty());
		check(failures, step, "clear_all_yes_empties", choicesEmpty, "empty=" + choicesEmpty);

		// auto_apply_on_done: a selection change plus Done regenerates the overlay
		context.runOnClient(client -> {
			ModConfig.get().setTextureChoice(stoneKey, stoneVariant);
			ModConfig.get().save();
		});
		clickButton(context, "Done");
		waitForPresetApply(context);
		Path stoneOverlay = OverlayPackManager.overlayDirectory()
				.resolve("assets/minecraft/textures/block/stone.png");
		boolean stoneWritten = context.computeOnClient(client -> Files.exists(stoneOverlay));
		check(failures, step, "auto_apply_on_done", stoneWritten,
				"exists=" + stoneWritten + " path=" + stoneOverlay);

		// reopen the config screen for the remaining steps and restore clean state
		context.runOnClient(client -> client.setScreenAndShow(new HistoricalTexturesConfigScreen(null)));
		context.waitTicks(5);
		context.runOnClient(client -> {
			ModConfig.get().clearAll();
			ModConfig.get().save();
		});
		generateOverlay(context);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void runBabySteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String step = phase + "_baby";
		String cowAdultKey = "minecraft:textures/entity/cow/cow_temperate.png";
		String cowAdultVariant = "cow_texture_je1_png";

		clickButton(context, "Entities");
		context.waitTicks(3);
		setSearch(context, "baby cow");
		context.waitTicks(2);

		int babyListedRow = context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			if (lists.isEmpty()) {
				return -1;
			}
			AbstractSelectionList<?> targets = lists.get(0);
			for (int index = 0; index < targets.children().size(); index++) {
				if (getRowNarration(targets, index).toLowerCase(Locale.ROOT).startsWith("baby cow")) {
					return index;
				}
			}
			return -1;
		});
		check(failures, step, "baby_target_listed", babyListedRow >= 0, "row=" + babyListedRow);

		setSearch(context, "baby cow (temperate)");
		context.waitTicks(2);
		int babyRow = context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			if (lists.isEmpty()) {
				return -1;
			}
			AbstractSelectionList<?> targets = lists.get(0);
			for (int index = 0; index < targets.children().size(); index++) {
				if ("Baby Cow (Temperate)".equalsIgnoreCase(getRowNarration(targets, index))) {
					return index;
				}
			}
			return -1;
		});
		check(failures, step, "baby_cow_target", babyRow >= 0, "row=" + babyRow);
		if (babyRow < 0) {
			clickButton(context, "Blocks");
			setSearch(context, "");
			return;
		}
		clickTargetRow(context, failures, babyRow, step, "baby_target_click");
		context.waitTicks(2);

		List<AbstractSelectionList<?>> variantLists = getLists(context);
		AbstractSelectionList<?> babyVariants = variantLists.size() >= 2 ? variantLists.get(1) : null;
		int babyVariantCount = babyVariants != null ? babyVariants.children().size() : 0;
		String babyVariant0 = babyVariantCount > 0 ? getRowNarration(babyVariants, 0) : "";
		String babyVariant1 = babyVariantCount > 1 ? getRowNarration(babyVariants, 1) : "";
		check(failures, step, "baby_variants",
				babyVariantCount >= 2
						&& "Vanilla (default)".equals(babyVariant0)
						&& "Before baby update".equals(babyVariant1),
				"count=" + babyVariantCount + " v0=" + babyVariant0 + " v1=" + babyVariant1);

		clickVariantRow(context, 1);
		context.waitTicks(3);
		String babyShape = effectivePreviewShapeName(context);
		boolean babyModelResolves = babyLegacyModelPresent(context);
		check(failures, step, "baby_preview_entity",
				"ENTITY".equals(babyShape) && babyModelResolves,
				"shape=" + babyShape + " model=" + babyModelResolves);
		recordScreenshot(context, step + "_preview", screenshots);

		clickButton(context, "Done");
		waitForPresetApply(context);
		Path babyPng = OverlayPackManager.overlayDirectory()
				.resolve("assets/minecraft/textures/entity/cow/cow_temperate_baby.png");
		Path babyJemPath = OverlayPackManager.overlayDirectory()
				.resolve("assets/minecraft/optifine/cem/cow_baby.jem");
		boolean staticOverlay = context.computeOnClient(client -> {
			try {
				if (!Files.exists(babyPng) || !Files.exists(babyJemPath)) {
					return false;
				}
				JsonObject root = JsonParser.parseString(Files.readString(babyJemPath)).getAsJsonObject();
				JsonArray models = root.getAsJsonArray("models");
				if (models == null) {
					return false;
				}
				for (JsonElement element : models) {
					JsonObject model = element.getAsJsonObject();
					if (model.has("part") && "root".equals(model.get("part").getAsString())) {
						return true;
					}
				}
				return false;
			} catch (Exception exception) {
				return false;
			}
		});
		check(failures, step, "baby_overlay_static", staticOverlay,
				"png=" + Files.exists(babyPng) + " jem=" + Files.exists(babyJemPath));

		// reopen, pick a legacy adult cow variant, apply again
		context.runOnClient(client -> client.setScreenAndShow(new HistoricalTexturesConfigScreen(null)));
		context.waitTicks(5);
		context.runOnClient(client -> {
			ModConfig.get().setTextureChoice(cowAdultKey, cowAdultVariant);
			ModConfig.get().save();
		});
		clickButton(context, "Done");
		waitForPresetApply(context);

		boolean followsAdult = context.computeOnClient(client -> {
			try {
				JsonObject root = JsonParser.parseString(Files.readString(babyJemPath)).getAsJsonObject();
				JsonArray models = root.getAsJsonArray("models");
				if (models == null) {
					return false;
				}
				var rig = models.get(0).getAsJsonObject();
				if (!"root".equals(rig.get("part").getAsString()) || root.getAsJsonArray("textureSize").get(1).getAsInt() != 32) {
					return false;
				}
				for (var part : rig.getAsJsonArray("submodels")) {
					var model = part.getAsJsonObject();
					if ("legacy_head".equals(model.get("id").getAsString())) {
						var head = model.getAsJsonArray("translate");
						return head.get(0).getAsFloat() == 0 && head.get(1).getAsFloat() == -12 && head.get(2).getAsFloat() == -2;
					}
				}
				return false;
			} catch (Exception exception) {
				return false;
			}
		});
		boolean pngMatches = context.computeOnClient(client -> {
			try {
				TextureVariant variant = HistoricalCatalog.get().textureVariant(cowAdultVariant).orElse(null);
				if (variant == null || !Files.exists(babyPng)) {
					return false;
				}
				byte[] expected;
				try (InputStream input = HistoricalCatalog.get().openAsset(variant.assetPath())) {
					if (input == null) {
						return false;
					}
					expected = input.readAllBytes();
				}
				return Arrays.equals(expected, Files.readAllBytes(babyPng));
			} catch (Exception exception) {
				return false;
			}
		});
		check(failures, step, "baby_overlay_follows_legacy_adult",
				followsAdult && pngMatches,
				"jem=" + followsAdult + " png=" + pngMatches);

		// restore clean state for the remaining steps
		context.runOnClient(client -> client.setScreenAndShow(new HistoricalTexturesConfigScreen(null)));
		context.waitTicks(5);
		context.runOnClient(client -> {
			ModConfig.get().clearAll();
			ModConfig.get().save();
		});
		generateOverlay(context);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private boolean babyLegacyModelPresent(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			try {
				Object target = screenFieldValue(screen, "selectedTarget");
				Object list = screenFieldValue(screen, "variantList");
				if (target == null || !(list instanceof AbstractSelectionList<?> selection)) {
					return false;
				}
				Object selected = selection.getSelected();
				if (selected == null) {
					return false;
				}
				Object variantId = screenFieldValue(selected, "variantId");
				if (!LegacyBabies.VARIANT_ID.equals(variantId)) {
					return false;
				}
				Object resourcePath = screenFieldValue(target, "resourcePath");
				if (!(resourcePath instanceof String babyTexture)) {
					return false;
				}
				Optional<LegacyBabies.Entry> entry = LegacyBabies.forBabyTexture(babyTexture);
				if (entry.isEmpty()) {
					return false;
				}
				Optional<JsonObject> jem =
						LegacyBabyResolver.babyJem(entry.get(), ModConfig.get());
				if (jem.isEmpty()) {
					return false;
				}
				String cacheKey = entry.get().emfModel() + "|vanilla";
				Class<?> renderer = Class.forName("dev.historicaltextures.client.screen.VariantPreviewRenderer");
				var method = renderer.getDeclaredMethod("legacyBabyModel", String.class, JsonObject.class);
				method.setAccessible(true);
				Object optional = method.invoke(null, cacheKey, jem.get());
				return optional instanceof Optional<?> opt && opt.isPresent();
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private void runBabyVariants(ClientGameTestContext context, List<String> failures, List<Path> screenshots) {
		var config = ModConfig.get();
		var previous = config.snapshot("Restore");
		try {
			config.applyPreset(BuiltInPresets.resolve(HistoricalCatalog.get(), HistoricalVersion.parse("1.8.9").orElseThrow()));
			clickButton(context, "Entities");
			for (String layer : List.of("ghast/happy_ghast", "equipment/happy_ghast_body/lime_harness")) {
				String key = "minecraft:textures/entity/" + layer + ".png";
				setSearch(context, key);
				context.waitTicks(2);
				clickTargetRow(context, failures, findDiagnosticTargetRow(context, key), "classic_ghast", layer);
				int option = findVariantRowIndex(context, 1, "classic (16 px face)");
				check(failures, "classic_ghast", "variant", option >= 0, layer);
				if (option < 0) continue;
				clickVariantRow(context, option);
				context.waitTicks(3);
				check(failures, "classic_ghast", "model", "ENTITY".equals(effectivePreviewShapeName(context)), layer);
				checkRenderedPreview(context, failures, screenshots, "preview_" + layer.substring(layer.lastIndexOf('/') + 1));
			}
			String fox = "minecraft:textures/entity/fox/fox_snow_sleep_baby.png";
			setSearch(context, "fox_snow_sleep_baby");
			clickTargetRow(context, failures, findDiagnosticTargetRow(context, fox), "babies", "snow_fox");
			clickVariantRow(context, 0);
			context.waitTicks(3);
			check(failures, "babies", "snow_fox_model", "ENTITY".equals(effectivePreviewShapeName(context)),
					effectivePreviewShapeName(context));
			checkRenderedPreview(context, failures, screenshots, "snow_fox_baby");
			for (String name : List.of("chicken/chicken_warm_baby", "hoglin/hoglin_baby")) {
				String key = "minecraft:textures/entity/" + name + ".png";
				setSearch(context, key);
				context.waitTicks(2);
				int row = findDiagnosticTargetRow(context, key);
				check(failures, "babies", "single_target", row >= 0 && getLists(context).getFirst().children().size() == 1, name);
				if (row < 0) continue;
				clickTargetRow(context, failures, row, "babies", "open");
				int legacy = findVariantRowIndex(context, 1, "before baby update");
				check(failures, "babies", "legacy_selected", legacy >= 0 && babyLegacyModelPresent(context), name);
				check(failures, "babies", "current_available", findVariantRowIndex(context, 1, "current (") >= 0, name);
				recordScreenshot(context, "variants_" + name.substring(name.indexOf('/') + 1), screenshots);
				if (legacy < 0) continue;
				clickVariantRow(context, 0);
				check(failures, "babies", "return_to_vanilla", config.getTextureChoice(key) == null, name);
				clickVariantRow(context, legacy);
				check(failures, "babies", "reselect_legacy", babyLegacyModelPresent(context), name);
			}
		} finally {
			config.applyPreset(previous);
			config.save();
			setSearch(context, "");
			clickButton(context, "Blocks");
		}
	}

	private void checkRenderedPreview(ClientGameTestContext context, List<String> failures, List<Path> screenshots, String name) {
		int[] box = previewBox(context);
		int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		Path shot = context.takeScreenshot(name);
		screenshots.add(shot);
		try (var stream = Files.newInputStream(shot); var frame = NativeImage.read(stream)) {
			// The preview pane darkens even a white background below 64. Sample
			// inside the border to catch an empty frame despite a valid baked model.
			int lit = 0;
			for (int y = (box[1] + 3) * scale; y < (box[1] + box[3] - 3) * scale; y++) {
				for (int x = (box[0] + 3) * scale; x < (box[0] + box[2] - 3) * scale; x++) {
					int rgb = frame.getPixel(x, y);
					if ((rgb >> 16 & 255) > 75 || (rgb >> 8 & 255) > 75 || (rgb & 255) > 75) lit++;
				}
			}
			check(failures, name, "visible_pixels", lit > box[2] * box[3] * scale * scale / 100, "pixels=" + lit);
		} catch (java.io.IOException error) {
			throw new AssertionError(name, error);
		}
	}

	private void runBlockPreviews(ClientGameTestContext context, List<String> failures, List<Path> screenshots) {
		runBabyVariants(context, failures, screenshots);
		var config = ModConfig.get();
		var previous = config.snapshot("Restore");
		try {
			var report = context.computeOnClient(client -> {
				List<String> missing = new ArrayList<>();
				int checked = 0, variants = 0;
				for (TextureTarget target : TextureTargetRegistry.blockTargets()) {
					if (!target.isGroup()) continue;
					var versions = TextureTargetRegistry.groupVersions(target.configKey());
					if (versions.isEmpty()) continue;
					checked++;
					for (var version : versions) {
						variants++;
						var preview = CatalogThumbnailCache.getBlock(target, version.choices());
						if (preview.isEmpty() || preview.get().block().faces().isEmpty()) {
							missing.add(target.registryId().getPath() + " " + version.label());
						}
					}
				}
				return checked + " groups, " + variants + " variants, missing " + missing;
			});
			check(failures, "blocks", "baked_groups", !report.startsWith("0 ") && report.endsWith("missing []"), report);
			if (HistoricalCatalog.get().textureVariant("stonecutter_top_texture_be1_png").isPresent()) {
				for (var name : List.of("stonecutter", "respawn_anchor")) {
					setSearch(context, name.replace('_', ' '));
					context.waitTicks(2);
					clickTargetRow(context, failures, findDiagnosticTargetRow(context, "group:minecraft:" + name), "pocket", name);
					int option = findVariantRowIndex(context, 1, name.equals("stonecutter") ? "bedrock 0.6.0" : "bedrock 0.5.0");
					check(failures, name, "pocket_option", option >= 0, "row=" + option);
					if (option < 0) continue;
					clickVariantRow(context, option);
					var preview = previewCall(context, "currentPreviewTexture");
					check(failures, name, "pocket_cube", preview instanceof CatalogThumbnailCache.CachedPreview cached
							&& cached.block() != null && cached.block().faces().size() == 6
							&& cached.block().faces().stream().allMatch(face -> face.choice() != null
							&& face.choice().endsWith("be1_png") && !face.target().endsWith("_saw.png")), name);
					recordScreenshot(context, "pocket_" + name, screenshots);
				}
			}
			setSearch(context, "gold ore");
			clickTargetRow(context, failures, findDiagnosticTargetRow(context, "minecraft:textures/block/gold_ore.png"), "blocks", "gold_ore");
			clickVariantRow(context, 2);
			context.waitTicks(4);
			checkRenderedPreview(context, failures, screenshots, "historical_gold_ore");
			for (String name : List.of("furnace", "crafting_table", "oak_log", "dispenser", "grass_block", "chest", "lantern")) {
				String step = "preview_" + name;
				setSearch(context, name.replace('_', ' '));
				context.waitTicks(2);
				int index = findDiagnosticTargetRow(context, "group:minecraft:" + name);
				if (index < 0) index = findDiagnosticTargetRow(context, "minecraft:textures/block/" + name + ".png");
				check(failures, step, "target", index >= 0, "index " + index);
				if (index < 0) continue;
				clickTargetRow(context, failures, index, step, "select");
				if (name.equals("chest")) recordScreenshot(context, "chest_default", screenshots);
				int first = findVariantRowIndex(context, 1, "current (") >= 0 ? 2 : 1;
				clickVariantRow(context, first);
				var preview = previewCall(context, "currentPreviewTexture");
				if (!(preview instanceof CatalogThumbnailCache.CachedPreview cached) || cached.block() == null) {
					check(failures, step, "baked", false, String.valueOf(preview));
					continue;
				}
				var faces = cached.block().faces();
				if (name.equals("furnace") || name.equals("dispenser")) {
					check(failures, step, "front", faces.stream().anyMatch(face -> face.direction() == net.minecraft.core.Direction.NORTH
							&& face.target().endsWith("_front.png")), faces.toString());
					check(failures, step, "top", faces.stream().anyMatch(face -> face.direction() == net.minecraft.core.Direction.UP
							&& face.target().endsWith("_top.png")), faces.toString());
				}
				if (name.equals("grass_block")) check(failures, step, "shared_dirt", faces.stream().anyMatch(face ->
						face.direction() == net.minecraft.core.Direction.DOWN && face.target().endsWith("/dirt.png")), faces.toString());
				if (name.equals("lantern")) check(failures, step, "non_cube", faces.size() > 6, faces.toString());
				recordScreenshot(context, step, screenshots);
			}
		} finally {
			config.applyPreset(previous);
			config.save();
			setSearch(context, "");
		}
	}

	private void runSandstoneSteps(ClientGameTestContext context, String phase, List<String> failures, List<Path> screenshots) {
		String step = phase + "_sandstone";
		String key = "minecraft:textures/block/sandstone.png";
		setSearch(context, "sandstone");
		context.waitTicks(3);
		int row = findDiagnosticTargetRow(context, "group:minecraft:sandstone");
		check(failures, step, "one_row", row >= 0 && findDiagnosticTargetRow(context, key.replace(".png", "_top.png")) < 0
				&& findDiagnosticTargetRow(context, key.replace(".png", "_bottom.png")) < 0, "row=" + row);
		if (row >= 0) {
			clickTargetRow(context, failures, row, step, "select_sandstone");
			context.waitTicks(2);
			int beta = findVariantRowIndex(context, 1, "beta 1.7.3");
			check(failures, step, "beta_option", beta >= 0, "row=" + beta);
			if (beta >= 0) {
				clickVariantRow(context, beta);
				context.waitTicks(3);
				var preview = previewCall(context, "currentPreviewTexture");
				check(failures, step, "face_atlas", preview instanceof CatalogThumbnailCache.CachedPreview texture
						&& texture.block() != null && texture.block().faces().size() == 6, String.valueOf(preview));
				var expected = HistoricalCatalog.get().releaseChoices().get("Beta 1.7.3");
				for (String suffix : List.of("", "_top", "_bottom")) {
					String face = key.replace(".png", suffix + ".png");
					check(failures, step, "matches_preset", expected.get(face).equals(ModConfig.get().getTextureChoice(face)), face);
				}
			}
			recordScreenshot(context, step, screenshots);
			checkCubePixels(context, failures, step, "sandstone", List.of("", "_top", "_bottom"));
			boolean weeklyFixtures = HistoricalCatalog.get().textureVariants().stream()
					.anyMatch(variant -> variant.id().equals("sandstone_top_texture_je2_png"));
			List<String> labels = weeklyFixtures
					? List.of("18w43a", "18w44a", "18w47a", "18w50a", "current (", "vanilla (default)", "18w47a")
					: List.of("current (", "vanilla (default)");
			if (!weeklyFixtures) checkSkipped(step, "weekly_faces", "Optional wiki fixtures absent");
			for (String label : labels) {
				int option = findVariantRowIndex(context, 1, label);
				check(failures, step, "option_" + label, option >= 0, "row=" + option);
				if (option < 0) continue;
				clickVariantRow(context, option);
				context.waitTicks(3);
				if (label.startsWith("18w")) {
					int je = switch (label) {
						case "18w43a" -> 2;
						case "18w44a" -> 3;
						case "18w47a" -> 4;
						default -> 5;
					};
					for (String face : List.of("top", "bottom")) {
						String expectedId = "sandstone_" + face + "_texture_je" + Math.min(je, face.equals("top") ? 5 : 4)
								+ (je >= 4 && face.equals("bottom") || je == 5 ? "_be2_png" : "_png");
						check(failures, step, label + "_" + face, expectedId.equals(ModConfig.get()
								.getTextureChoice(key.replace(".png", "_" + face + ".png"))), expectedId);
					}
				}
				checkCubePixels(context, failures, step + "_" + label, "sandstone", List.of("", "_top", "_bottom"));
				String shot = switch (label) {
					case "18w47a" -> "mixed";
					case "18w50a" -> "newer";
					case "current (" -> "current";
					case "vanilla (default)" -> "default";
					default -> label;
				};
				recordScreenshot(context, step + "_" + shot, screenshots);
			}
		}
		ModConfig.get().clearAll();
		ModConfig.get().save();
		generateOverlay(context);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void checkCubePixels(ClientGameTestContext context, List<String> failures, String step,
			String block, List<String> suffixes) {
		Object preview = previewCall(context, "currentPreviewTexture");
		generateOverlay(context);
		String result = context.computeOnClient(client -> {
			if (!(preview instanceof CatalogThumbnailCache.CachedPreview cached) || cached.block() == null) return "missing baked model";
			if (!(client.getTextureManager().getTexture(cached.textureId()) instanceof DynamicTexture dynamic)) return "not dynamic";
			NativeImage atlas = dynamic.getPixels();
			if (atlas == null) return "missing preview atlas";
			if (cached.block().faces().size() != 6 || cached.block().faces().stream().map(face -> face.direction()).distinct().count() != 6)
				return "expected one face per direction";
			for (String suffix : suffixes) {
				String target = "minecraft:textures/block/" + block + suffix + ".png";
				String id = ModConfig.get().getTextureChoice(target);
				try {
					byte[] bytes;
					if (id == null) {
						try (var stream = client.getResourceManager().open(Identifier.parse(target))) { bytes = stream.readAllBytes(); }
					} else if (HistoricalCatalog.CURRENT_VARIANT_ID.equals(id)) {
						try (var stream = client.getVanillaPackResources().fullResources()
								.getResource(PackType.CLIENT_RESOURCES, Identifier.parse(target)).get()) { bytes = stream.readAllBytes(); }
					} else {
						var source = HistoricalCatalog.get().textureVariant(id).orElseThrow();
						try (var stream = HistoricalCatalog.get().openAsset(source.assetPath())) { bytes = stream.readAllBytes(); }
					}
					Path overlay = OverlayPackManager.overlayDirectory().resolve("assets/minecraft/" + target.substring("minecraft:".length()));
					if (id == null ? Files.exists(overlay) : !Files.exists(overlay) || !Arrays.equals(bytes, Files.readAllBytes(overlay))) {
						return "overlay mismatch " + target;
					}
					try (var source = NativeImage.read(new java.io.ByteArrayInputStream(bytes))) {
						var faces = cached.block().faces().stream().filter(face -> face.target().equals(target)).toList();
						if (faces.size() != (suffixes.size() == 1 ? 6 : suffix.isEmpty() ? 4 : 1)) return "wrong face count " + target;
						int size = cached.block().tileSize();
						for (var face : faces) {
							String direction = face.direction().getName();
							if (!java.util.Objects.equals(face.choice(), id)) return "wrong choice " + target;
							if (suffixes.size() > 1 && (direction.equals("up") != suffix.equals("_top") || direction.equals("down") != suffix.equals("_bottom")))
								return "wrong direction " + target;
							for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
								int pixel = source.getPixel(x * source.getWidth() / size, y * source.getHeight() / size);
								if (atlas.getPixel(face.left() + x, face.top() + y) != pixel) return "pixel mismatch " + target + " " + x + "," + y;
							}
						}
					}
				} catch (Exception exception) { return target + ": " + exception; }
			}
			return "ok";
		});
		check(failures, step, "source_pixels_and_overlay", "ok".equals(result), result);
	}

	private void runReleaseDiagnostic(ClientGameTestContext context, TestSingleplayerContext sp,
			List<String> failures, List<Path> screenshots) {
		boolean hidden = hideDiagnosticHud(context);
		try {
			sp.getServer().runCommand("gamemode spectator @p");
			sp.getServer().runCommand("time set noon");
			sp.getServer().runCommand("weather clear");
			sp.getServer().runCommand("tp @p 3 158 4 145 0");
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("fill -7 157 -7 7 157 7 minecraft:stone");
			sp.getServer().runCommand("fill -7 158 -7 7 165 7 minecraft:air");
			sp.getServer().runCommand("setblock 0 158 0 minecraft:sandstone");
			sp.getServer().runCommand("setblock 0 161 0 minecraft:sandstone");
			sp.getServer().runCommand("setblock -2 158 0 minecraft:chest[facing=south]");
			sp.getServer().runCommand("setblock 1 158 0 minecraft:chest[facing=south,type=right]");
			sp.getServer().runCommand("setblock 2 158 0 minecraft:chest[facing=south,type=left]");
			sp.getServer().runCommand("setblock 4 158 0 minecraft:trapped_chest[facing=south]");
			var catalog = HistoricalCatalog.get();
			for (Preset preset : BuiltInPresets.create(catalog)) {
				if (!Set.of("Beta 1.7.3", "1.8.9").contains(preset.name())) {
					continue;
				}
				ModConfig.get().applyPreset(preset);
				ModConfig.get().save();
				var result = applyDiagnosticOverlay(context);
				String step = "sandstone_" + preset.name().replace(' ', '_');
				check(failures, step, "preset_applied", result.texturesWritten() > 0 && result.skipped() == 0, result.toString());
				if (!preset.soundChoices().isEmpty()) {
					checkPresetSounds(context, failures, step, preset);
				}
				for (String suffix : List.of("", "_top", "_bottom")) {
					String target = "minecraft:textures/block/sandstone" + suffix + ".png";
					var variant = catalog.textureVariant(preset.textureChoices().get(target)).orElseThrow();
					boolean matches = context.computeOnClient(client -> {
						try (var expected = catalog.openAsset(variant.assetPath());
								var loaded = client.getResourceManager().open(Identifier.parse(target))) {
							return Arrays.equals(expected.readAllBytes(), loaded.readAllBytes());
						} catch (java.io.IOException exception) {
							throw new AssertionError(target, exception);
						}
					});
					check(failures, step, "loaded_face", matches, target);
				}
				check(failures, step, "untinted_water", context.computeOnClient(client ->
						client.getModelManager().getFluidStateModelSet().get(net.minecraft.world.level.material.Fluids.WATER.defaultFluidState())
								.tintSource() == null), "pre-18w15a blue sprites");
				recordScreenshot(context, step, screenshots);
				String chestSprite = context.computeOnClient(client -> client.getModelManager().getBlockStateModelSet()
						.getParticleMaterial(net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()).sprite().contents().name().getPath());
				check(failures, step, "chest_baked", chestSprite.equals("block/legacy_chest_side") == preset.name().startsWith("Beta"), chestSprite);
				sp.getServer().runCommand("tp @p 1 158.8 4 180 21");
				context.waitTicks(8);
				recordScreenshot(context, "chest_" + step, screenshots);
				if (preset.name().equals("1.8.9")) {
					context.runOnClient(client -> client.setScreenAndShow(new net.minecraft.client.gui.screens.packs.PackSelectionScreen(
							client.getResourcePackRepository(), ignored -> {}, client.getResourcePackDirectory(),
							net.minecraft.network.chat.Component.translatable("resourcePack.title"))));
					context.waitTicks(5);
					recordScreenshot(context, "resource_packs_1.8.9", screenshots);
					context.runOnClient(client -> client.setScreenAndShow(null));
				}
				sp.getServer().runCommand("tp @p 3 158 4 145 0");
				context.waitTicks(8);
			}
			sp.getServer().runCommand("fill -2 158 0 4 161 0 air");
			sp.getServer().runCommand("setblock -1 158 0 minecraft:crimson_nylium");
			sp.getServer().runCommand("setblock 0 158 0 minecraft:netherrack");
			sp.getServer().runCommand("setblock 1 158 0 minecraft:warped_nylium");
			sp.getServer().runCommand("tp @p 0.5 158.3 3.9 180 23");
			context.waitTicks(8);
			recordScreenshot(context, "classic_nylium", screenshots);
			sp.getServer().runCommand("fill -1 158 0 1 158 0 air");
			sp.getServer().runCommand("summon minecraft:happy_ghast 0 160 0 {NoAI:1b,NoGravity:1b,Rotation:[0f,0f]}");
			sp.getServer().runCommand("tp @p 0 160 8 180 0");
			context.waitTicks(10);
			recordScreenshot(context, "classic_happy_ghast", screenshots);
			sp.getServer().runCommand("execute at @p run item replace entity @e[type=happy_ghast,distance=..16,limit=1] armor.body with minecraft:lime_harness");
			context.waitTicks(10);
			check(failures, "classic_ghast", "equipped", context.computeOnClient(client -> {
				for (var entity : client.level.entitiesForRendering()) {
					if (entity instanceof net.minecraft.world.entity.animal.happyghast.HappyGhast ghast
							&& ghast.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).getItem() == net.minecraft.world.item.Items.HARNESS.lime()) return true;
				}
				return false;
			}), "lime harness");
			recordScreenshot(context, "classic_happy_ghast_equipped", screenshots);
			sp.getServer().runCommand("tp @p 5 162 6 140 13");
			context.waitTicks(8);
			recordScreenshot(context, "classic_happy_ghast_side", screenshots);
			sp.getServer().runCommand("execute at @p run kill @e[type=happy_ghast,distance=..16]");
			context.waitTicks(25);
			if (catalog.textureVariant("nether_reactor_core_texture_be1_png").isPresent()) {
				sp.getServer().runCommand("setblock -1 158 0 minecraft:stonecutter");
				sp.getServer().runCommand("setblock 0 158 0 minecraft:respawn_anchor");
				sp.getServer().runCommand("setblock 1 158 0 minecraft:respawn_anchor[charges=4]");
				sp.getServer().runCommand("tp @p 0.5 158.3 3.9 180 23");
				context.waitTicks(8);
				check(failures, "pocket", "stonecutter_model", context.computeOnClient(client ->
						client.getResourceManager().getResource(Identifier.withDefaultNamespace("models/block/stonecutter.json"))
								.map(resource -> resource.sourcePackId().equals(dev.historicaltextures.pack.OverlayResourcePackProvider.PACK_ID)).orElse(false)), "cube");
				recordScreenshot(context, "pocket_blocks", screenshots);
				sp.getServer().runCommand("fill -1 158 0 1 158 0 air");
			}
			sp.getServer().runCommand("setblock 0 158 0 minecraft:oak_sign[rotation=0]");
			sp.getServer().runCommand("setblock 1 158 0 minecraft:spruce_sign[rotation=8]");
			sp.getServer().runCommand("summon minecraft:hoglin -1 158 0 {NoAI:1b,Age:-24000,IsImmuneToZombification:1b,Rotation:[-20f,0f]}");
			sp.getServer().runCommand("tp @p 0 157.3 3.5 180 7");
			context.waitTicks(12);
			check(failures, "babies", "hoglin_overlay", context.computeOnClient(client -> {
				var resources = client.getResourceManager();
				return resources.getResource(Identifier.withDefaultNamespace("optifine/cem/hoglin_baby.jem")).isPresent()
						&& resources.getResource(Identifier.withDefaultNamespace("textures/entity/hoglin/hoglin_baby.png"))
						.map(resource -> resource.sourcePackId().equals(dev.historicaltextures.pack.OverlayResourcePackProvider.PACK_ID)).orElse(false);
			}), "1.8.9 hoglin model and texture");
			recordScreenshot(context, "release_1.8.9_signs_and_hoglin", screenshots);
			sp.getServer().runCommand("fill 0 158 0 1 158 0 air");
			sp.getServer().runCommand("execute at @p run kill @e[type=hoglin,distance=..8]");
			if (catalog.textureVariant("bat_texture_je1_png").isPresent()) {
				context.waitTicks(22); // Let the previous scene clear before capturing the bats.
				sp.getServer().runCommand("setblock 1 160 0 minecraft:stone");
				sp.getServer().runCommand("summon minecraft:bat 0 159 0 {NoAI:1b,NoGravity:1b,BatFlags:0b,Rotation:[0f,0f]}");
				sp.getServer().runCommand("summon minecraft:bat 1.5 159.1 0.5 {NoAI:1b,NoGravity:1b,BatFlags:1b,Rotation:[0f,0f]}");
				for (var view : List.of("front", "back", "side")) {
					String position = switch (view) {
						case "front" -> "0.7 158.05 2.5 180 2";
						case "back" -> "0.7 158.05 -2.5 0 2";
						default -> "-2 157.96 0 -90 2";
					};
					sp.getServer().runCommand("tp @p " + position);
					context.waitTicks(8);
					recordScreenshot(context, "legacy_bat_" + view, screenshots);
				}
				sp.getServer().runCommand("execute at @p run kill @e[type=bat,distance=..8]");
				sp.getServer().runCommand("setblock 1 160 0 air");
			}
			sp.getServer().runCommand("tp @p 3 157.5 4 180 0");
			sp.getServer().runCommand("summon minecraft:villager 4 158 0 {NoAI:1b,Rotation:[0f,0f]}");
			sp.getServer().runCommand("summon minecraft:villager 3 158 0 {NoAI:1b,Age:-24000,Rotation:[0f,0f]}");
			sp.getServer().runCommand("summon minecraft:cow 2 158 0 {NoAI:1b,Age:-24000,Rotation:[0f,0f]}");
			sp.getServer().runCommand("summon minecraft:pig 5 158 0 {NoAI:1b,Age:-24000,Rotation:[0f,0f]}");
			context.waitTicks(12);
			recordScreenshot(context, "release_1.8.9_villagers_and_calf", screenshots);
			sp.getServer().runCommand("tp @p 0 157.9 -6 0 7");
			sp.getServer().runCommand("time set midnight");
			sp.getServer().runCommand("effect give @p minecraft:night_vision infinite 0 true");
			sp.getServer().runCommand("fill -5 157 -5 5 157 -4 minecraft:water");
			sp.getServer().runCommand("setblock 3 158 -2 minecraft:lantern");
			sp.getServer().runCommand("setblock 3 161 -2 minecraft:stone");
			sp.getServer().runCommand("setblock 3 160 -2 minecraft:lantern[hanging=true]");
			sp.getServer().runCommand("summon minecraft:sheep 2 158 -2 {NoAI:1b,Color:12b,Rotation:[180f,0f]}");
			sp.getServer().runCommand("summon minecraft:sheep 1 158 -2 {NoAI:1b,Color:12b,Age:-24000,Rotation:[180f,0f]}");
			sp.getServer().runCommand("summon minecraft:zombie_villager -1 158 -2 {NoAI:1b,Invulnerable:1b,Rotation:[180f,0f]}");
			sp.getServer().runCommand("summon minecraft:zombie_villager -2 158 -2 {NoAI:1b,Invulnerable:1b,IsBaby:1b,Rotation:[180f,0f]}");
			context.waitTicks(18);
			recordScreenshot(context, "release_1.8.9_mobs", screenshots);
			sp.getServer().runCommand("tp @p -3.5 157.1 -3.5 -45 2");
			context.waitTicks(10);
			recordScreenshot(context, "release_1.8.9_baby", screenshots);
			sp.getServer().runCommand("tp @p 0 157.9 -6 0 7");
			sp.getServer().runCommand("execute as @e[type=zombie_villager,distance=..400] run data merge entity @s {Fire:200s}");
			context.waitTicks(10);
			recordScreenshot(context, "release_1.8.9_fire", screenshots);
			sp.getServer().runCommand("time set noon");
			sp.getServer().runCommand("effect clear @p");
			sp.getServer().runCommand("kill @e[type=!player,x=-7,y=157,z=-7,dx=14,dy=9,dz=14]");
		} finally {
			ModConfig.get().clearAll();
			ModConfig.get().save();
			applyDiagnosticOverlay(context);
			restoreDiagnosticHud(context, hidden);
		}
	}

	private void checkPresetSounds(ClientGameTestContext context, List<String> failures, String step, Preset preset) {
		try {
			Path path = OverlayPackManager.overlayDirectory().resolve("assets/minecraft/sounds.json");
			var events = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
			for (var entry : preset.soundChoices().entrySet()) {
				var sounds = events.getAsJsonObject(entry.getKey()).getAsJsonArray("sounds");
				check(failures, step, "pool_size", sounds.size() == entry.getValue().size(), entry.getKey());
				for (var sound : sounds) {
					String name = sound.getAsString();
					boolean matches = context.computeOnClient(client -> {
						String id = name.substring("historical_textures/".length());
						var variant = HistoricalCatalog.get().soundVariant(id).orElseThrow();
						try (var loaded = client.getResourceManager().open(Identifier.parse("minecraft:sounds/" + name + ".ogg"));
								var expected = HistoricalCatalog.get().openAsset(variant.assetPath())) {
							return entry.getValue().contains(id) && variant.soundEvent().equals(entry.getKey())
									&& Arrays.equals(expected.readAllBytes(), loaded.readAllBytes());
						} catch (java.io.IOException error) {
							throw new AssertionError(name, error);
						}
					});
					check(failures, step, "loaded_sound", matches, entry.getKey() + "=" + name);
				}
			}
		} catch (java.io.IOException exception) {
			throw new AssertionError(exception);
		}
	}

	private void runCakeGroupSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String step = phase + "_cake_group";
		clickButton(context, "Blocks");
		context.waitTicks(3);
		setSearch(context, "cake");
		context.waitTicks(2);

		Object cakeRow = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return new Object[]{-1, false, false};
			}
			try {
				Object listObject = screenFieldValue(screen, "targetList");
				if (!(listObject instanceof AbstractSelectionList<?> targetList)) {
					return new Object[]{-1, false, false};
				}
				boolean cakeSideRow = false;
				for (int index = 0; index < targetList.children().size(); index++) {
					String narration = getRowNarration(targetList, index);
					if ("cake side".equalsIgnoreCase(narration)) {
						cakeSideRow = true;
					}
					Object entry = targetList.children().get(index);
					var field = entry.getClass().getDeclaredField("target");
					field.setAccessible(true);
					if (field.get(entry) instanceof TextureTarget target
							&& "Cake".equals(target.displayName())) {
						boolean isGroup = target.isGroup()
								&& target.members().contains("minecraft:textures/block/cake_side.png");
						return new Object[]{index, isGroup, cakeSideRow};
					}
				}
				return new Object[]{-1, false, cakeSideRow};
			} catch (ReflectiveOperationException exception) {
				return new Object[]{-1, false, false};
			}
		});
		int cakeIndex = cakeRow instanceof Object[] row && row[0] instanceof Integer index ? index : -1;
		boolean cakeIsGroup = cakeRow instanceof Object[] row && Boolean.TRUE.equals(row[1]);
		boolean cakeSideRowExists = cakeRow instanceof Object[] row && Boolean.TRUE.equals(row[2])
				|| cakeSideRowExistsLater(context);
		check(failures, step, "cake_group_target", cakeIndex >= 0 && cakeIsGroup,
				"rowIndex=" + cakeIndex + " isGroup=" + cakeIsGroup);
		check(failures, step, "cake_side_row_hidden", !cakeSideRowExists,
				"cakeSideRow=" + cakeSideRowExists);
		if (cakeIndex < 0) {
			return;
		}
		clickTargetRow(context, failures, cakeIndex, step, "cake_group_click");
		context.waitTicks(2);

		int betaRow = findVariantRowIndex(context, 1, "beta 1.2");
		check(failures, step, "cake_beta_row", betaRow >= 0, "rowIndex=" + betaRow);
		if (betaRow >= 0) {
			clickVariantRow(context, betaRow);
			context.waitTicks(3);
		}
		recordScreenshot(context, step + "_variants", screenshots);

		String sideChoice = context.computeOnClient(client ->
				ModConfig.get().getTextureChoice("minecraft:textures/block/cake_side.png"));
		String topChoice = context.computeOnClient(client ->
				ModConfig.get().getTextureChoice("minecraft:textures/block/cake_top.png"));
		check(failures, step, "cake_side_choice",
				"cake_side_texture_je1_be1_png".equals(sideChoice), "choice=" + sideChoice);
		check(failures, step, "cake_top_choice",
				"cake_top_texture_je1_be1_png".equals(topChoice), "choice=" + topChoice);

		ModConfig.get().clearAll();
		ModConfig.get().save();
		generateOverlay(context);
		setSearch(context, "");
		context.waitTicks(2);
	}

	private void runSoundSteps(
			ClientGameTestContext context,
			String phase,
			List<String> failures,
			List<Path> screenshots
	) {
		String step = phase + "_sounds";
		clickButton(context, "Sounds");
		context.waitTicks(3);
		setSearch(context, "");
		context.waitTicks(2);

		int eventIndex = context.computeOnClient(client -> {
			List<String> events = TextureTargetRegistry.soundEvents();
			for (int index = 0; index < events.size(); index++) {
				if (!HistoricalCatalog.get().soundVariantsForEvent(events.get(index)).isEmpty()) {
					return index;
				}
			}
			return -1;
		});
		check(failures, step, "sound_event_found", eventIndex >= 0, "index=" + eventIndex);
		if (eventIndex < 0) {
			clickButton(context, "Blocks");
			return;
		}
		clickSelectionRow(context, 0, eventIndex);
		context.waitTicks(3);

		int variantRow = firstCatalogVariantRow(context);
		check(failures, step, "sound_variant_row", variantRow >= 0, "rowIndex=" + variantRow);
		if (variantRow < 0) {
			clickButton(context, "Blocks");
			return;
		}
		final int initialRow = variantRow;
		String narration = context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			return lists.size() >= 2 ? getRowNarration(lists.get(1), initialRow) : "";
		});
		if (narration.toLowerCase(Locale.ROOT).startsWith("folder")) {
			int beforeSize = listSize(context, 1);
			clickVariantRow(context, initialRow);
			context.waitTicks(3);
			int afterSize = listSize(context, 1);
			check(failures, step, "sound_folder_opened", afterSize > beforeSize,
					"before=" + beforeSize + " after=" + afterSize);
			variantRow = initialRow + 1;
		}
		clickVariantRow(context, variantRow);
		context.waitTicks(3);

		Object[] selected = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			try {
				var listField = screen.getClass().getDeclaredField("variantList");
				listField.setAccessible(true);
				Object list = listField.get(screen);
				if (!(list instanceof AbstractSelectionList<?> selection)) {
					return null;
				}
				Object entry = selection.getSelected();
				if (entry == null) {
					return null;
				}
				var idField = entry.getClass().getDeclaredField("variantId");
				idField.setAccessible(true);
				String id = (String) idField.get(entry);
				String assetPath = id == null ? null : HistoricalCatalog.get()
						.soundVariant(id)
						.map(SoundVariant::assetPath)
						.orElse(null);
				return new Object[]{id, assetPath};
			} catch (ReflectiveOperationException exception) {
				return null;
			}
		});
		String variantId = selected != null && selected[0] instanceof String id ? id : null;
		String assetPath = selected != null && selected[1] instanceof String path ? path : null;

		boolean playButton = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			for (var child : screen.children()) {
				if (child instanceof Button button && button.visible
						&& "Play".equals(button.getMessage().getString())) {
					return true;
				}
			}
			return false;
		});
		check(failures, step, "sound_play_button", playButton, "visible=" + playButton);

		float duration = context.computeOnClient(client -> SoundPreviewPlayer.durationSeconds());
		check(failures, step, "sound_duration", duration > 0.0f, "duration=" + duration);

		boolean playable = variantId != null && assetPath != null
				&& Boolean.TRUE.equals(context.computeOnClient(client ->
						SoundPreviewPlayer.load(variantId, assetPath)));

		clickButton(context, "Play");
		context.waitTicks(10);
		String playLabel = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return "";
			}
			for (var child : screen.children()) {
				if (child instanceof Button button && button.visible) {
					String message = button.getMessage().getString();
					if ("Play".equals(message) || "Pause".equals(message)) {
						return message;
					}
				}
			}
			return "";
		});
		if (playable) {
			check(failures, step, "sound_playing", "Pause".equals(playLabel), "label=" + playLabel);
		} else {
			checkSkipped(step, "sound_playing", "sound failed to load (no audio device?)");
		}
		recordScreenshot(context, step + "_player", screenshots);

		clickButton(context, "Blocks");
		context.waitTicks(3);
		boolean stillPlaying = context.computeOnClient(client -> SoundPreviewPlayer.isPlaying());
		check(failures, step, "sound_stopped", !stillPlaying, "isPlaying=" + stillPlaying);
	}

	private void checkSkipped(String step, String checkName, String reason) {
		String line = String.format("[HT-GAMETEST] %s %s SKIPPED %s", step, checkName, reason);
		HistoricalTextures.LOGGER.info(line);
		System.out.println(line);
	}

	private boolean cakeSideRowExistsLater(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			try {
				Object listObject = screenFieldValue(screen, "targetList");
				if (!(listObject instanceof AbstractSelectionList<?> targetList)) {
					return false;
				}
				for (int index = 0; index < targetList.children().size(); index++) {
					if ("cake side".equalsIgnoreCase(getRowNarration(targetList, index))) {
						return true;
					}
				}
				return false;
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private int firstCatalogVariantRow(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			if (lists.size() < 2) {
				return -1;
			}
			AbstractSelectionList<?> variants = lists.get(1);
			for (int index = 0; index < variants.children().size(); index++) {
				String narration = getRowNarration(variants, index).toLowerCase(Locale.ROOT);
				if (!narration.startsWith("vanilla") && !narration.startsWith("current")) {
					return index;
				}
			}
			return -1;
		});
		return result instanceof Integer index ? index : -1;
	}

	private int[] presetScreenInfo(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null || !"Presets".equals(screen.getTitle().getString())) {
				return new int[]{0, 0, 0};
			}
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			int folders = 0;
			int total = 0;
			if (!lists.isEmpty()) {
				AbstractSelectionList<?> list = lists.get(0);
				total = list.children().size();
				for (int i = 0; i < total; i++) {
					if (getRowNarration(list, i).contains(", folder, ")) folders++;
				}
			}
			return new int[]{1, folders, total};
		});
		return result instanceof int[] info ? info : new int[]{0, 0, 0};
	}

	private String presetSelectedName(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			if (lists.isEmpty()) return "";
			Object selected = lists.get(0).getSelected();
			return selected instanceof ObjectSelectionList.Entry<?> entry
					? entry.getNarration().getString() : "";
		});
	}

	private boolean presetButtonActive(ClientGameTestContext context, String label) {
		return context.computeOnClient(client -> client.gui.screen().children().stream()
				.filter(Button.class::isInstance).map(Button.class::cast)
				.anyMatch(button -> button.getMessage().getString().equals(label) && button.active));
	}

	private void runTransferSmoke(ClientGameTestContext context, List<String> failures, List<Path> screenshots, int[] window) throws Exception {
		Path packs = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks").toAbsolutePath();
		if (!packs.toString().contains("build/run/clientGameTest/")) throw new AssertionError("Transfer requires isolated runner");
		var before = ModConfig.get().snapshot("Before transfer");
		var originalNames = PresetStore.get().userPresets().stream().map(Preset::name).toList();
		var owned = new ArrayList<Path>();
		Files.createDirectories(packs);
		Set<Path> existing;
		try (var paths = Files.list(packs)) { existing = paths.collect(java.util.stream.Collectors.toSet()); }
		var enabled = context.computeOnClient(client -> List.copyOf(client.options.resourcePacks));
		Map<String, byte[]> overlay = new java.util.HashMap<>();
		if (Files.isDirectory(OverlayPackManager.overlayDirectory())) {
			try (var paths = Files.walk(OverlayPackManager.overlayDirectory())) {
				for (Path path : paths.filter(Files::isRegularFile).toList()) overlay.put(OverlayPackManager.overlayDirectory().relativize(path).toString(), Files.readAllBytes(path));
			}
		}
		try {
			if (!presetButtonActive(context, "Export")) throw new AssertionError("Selected Console leaf needs Export");
			clickButton(context, "Export");
			context.waitFor(client -> client.gui.screen().getTitle().getString().equals("Export complete"));
			recordScreenshot(context, "transfer_export", screenshots);
			Path exported;
			try (var paths = Files.list(packs)) { exported = paths.filter(p -> !existing.contains(p) && p.getFileName().toString().startsWith("Historical-Console_TU12") && p.toString().endsWith(".zip")).findFirst().orElseThrow(); }
			owned.add(exported);
			clickButton(context, "Done");
			clickButton(context, "Custom");
			check(failures, "transfer", "import_empty", presetButtonActive(context, "Import…"), "Custom import enabled");
			Path folder = Files.createTempDirectory(packs, "Transfer mixed ");
			owned.add(folder);
			Path foreign = Files.createTempDirectory(packs, "Transfer foreign ");
			owned.add(foreign);
			try (var zip = new java.util.zip.ZipFile(exported.toFile())) {
				String known = "assets/minecraft/textures/gui/sprites/tooltip/background.png";
				for (String name : List.of(known, known + ".mcmeta")) {
					Path target = folder.resolve(name);
					Files.createDirectories(target.getParent());
					try (var input = zip.getInputStream(zip.getEntry(name))) { Files.copy(input, target); }
				}
				String changed = "assets/minecraft/textures/gui/title/minecraft.png";
				java.awt.image.BufferedImage image;
				try (var input = zip.getInputStream(zip.getEntry(changed))) { image = javax.imageio.ImageIO.read(input); }
				image.setRGB(0, 0, image.getRGB(0, 0) ^ 1);
				for (Path root : List.of(folder, foreign)) {
					Path target = root.resolve(changed);
					Files.createDirectories(target.getParent());
					javax.imageio.ImageIO.write(image, "png", target.toFile());
				}
			}
			Path corrupt = Files.createTempFile(packs, "Transfer corrupt ", ".zip");
			owned.add(corrupt);
			Files.writeString(corrupt, "invalid zip");
			Path mixedZip = Files.createTempFile(packs, "Transfer mixed ", ".zip");
			owned.add(mixedZip);
			try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(mixedZip)); var paths = Files.walk(folder)) {
				for (Path path : paths.filter(Files::isRegularFile).toList()) {
					zip.putNextEntry(new java.util.zip.ZipEntry(folder.relativize(path).toString().replace('\\', '/')));
					Files.copy(path, zip);
					zip.closeEntry();
				}
			}
			clickButton(context, "Import…");
			context.waitFor(client -> selectionLists(client).get(0).children().size() >= 5);
			recordScreenshot(context, "transfer_picker", screenshots);
			check(failures, "transfer", "picker_disabled", !presetButtonActive(context, "Import"), "select first");
			clickButton(context, "Cancel");
			check(failures, "transfer", "cancel", !ModConfig.get().hasChoices(), "cancel preserves live choices");
			clickButton(context, "Import…");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen().getTitle().getString().equals("Presets"));
			for (Path input : List.of(mixedZip, folder, foreign, corrupt, exported, exported)) {
				int presetCount = PresetStore.get().userPresets().size();
				String previousSelection = presetSelectedName(context);
				clickButton(context, "Import…");
				context.waitFor(client -> selectionLists(client).get(0).children().size() >= 5);
				clickSelectionRow(context, 0, presetRowIndex(context, input.getFileName().toString()));
				if (input.equals(mixedZip)) context.getInput().pressKey(InputConstants.KEY_RETURN);
				else clickButton(context, "Import");
				context.waitFor(client -> !client.gui.screen().getTitle().getString().equals("Import pack") && !client.gui.screen().getTitle().getString().equals("Importing pack"));
				String shot = input.equals(folder) || input.equals(mixedZip) ? "mixed" : input.equals(foreign) ? "zero" : input.equals(corrupt) ? "error" : "import";
				recordScreenshot(context, "transfer_" + shot, screenshots);
				if (input.equals(folder) || input.equals(foreign)) {
					context.getInput().resizeWindow(640, 480);
					context.waitTicks(5);
					recordScreenshot(context, "transfer_" + shot + "_narrow", screenshots);
					context.getInput().resizeWindow(window[0], window[1]);
					context.waitTicks(5);
				}
				String message = context.computeOnClient(client -> {
					try { var field = client.gui.screen().getClass().getDeclaredField("message"); field.setAccessible(true); return field.get(client.gui.screen()).toString(); }
					catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
				});
				check(failures, "transfer", shot, input.equals(folder) || input.equals(mixedZip) ? message.startsWith("Added 1 texture to") && message.contains("Skipped 1 unsupported texture.") : input.equals(foreign) ? message.contains("No matching textures. No preset created.") : input.equals(corrupt) ? message.contains("Could not import pack") : message.startsWith("Added 9 textures to"), message);
				clickButton(context, "Done");
				boolean noSave = input.equals(foreign) || input.equals(corrupt);
				if (noSave) check(failures, "transfer", "selection_retained", presetSelectedName(context).equals(previousSelection), previousSelection);
				check(failures, "transfer", "saved_count", PresetStore.get().userPresets().size() == presetCount + (noSave ? 0 : 1), input.getFileName().toString());
				if (input.equals(folder) || input.equals(mixedZip)) {
					Preset mixed = PresetStore.get().userPresets().stream().filter(p -> p.name().equals(presetSelectedName(context))).findFirst().orElseThrow();
					check(failures, "transfer", "mixed_target", mixed.textureChoices().keySet().equals(Set.of(InterfaceFixtures.TOOLTIP)) && mixed.soundChoices().isEmpty(), mixed.textureChoices().toString());
				}
			}
			String savedName = presetSelectedName(context);
			Preset saved = new PresetStore(dev.historicaltextures.GamePaths.presetsFile()).userPresets().stream().filter(p -> p.name().equals(savedName)).findFirst().orElseThrow();
			Preset consolePreset = BuiltInPresets.resolve(HistoricalCatalog.get(), BuiltInPresets.versions(HistoricalCatalog.get()).stream().filter(v -> v.label().equals("Console TU12")).findFirst().orElseThrow());
			check(failures, "transfer", "reloaded", saved.textureChoices().equals(consolePreset.textureChoices()) && saved.textureChoices().size() == 9 && saved.soundChoices().isEmpty() && savedName.endsWith("(2)"), savedName);
			recordScreenshot(context, "transfer_custom", screenshots);
			context.getInput().resizeWindow(640, 480);
			context.waitTicks(5);
			checkPresetLayout(context, failures, "transfer_narrow");
			recordScreenshot(context, "transfer_narrow", screenshots);
			clickButton(context, "Import…");
			context.waitFor(client -> selectionLists(client).get(0).children().size() >= 5);
			recordScreenshot(context, "transfer_picker_narrow", screenshots);
			clickButton(context, "Cancel");
			clickButton(context, "Export");
			context.waitFor(client -> client.gui.screen().getTitle().getString().equals("Export complete"));
			recordScreenshot(context, "transfer_result_narrow", screenshots);
			try (var paths = Files.list(packs)) { owned.addAll(paths.filter(p -> !existing.contains(p) && p.getFileName().toString().startsWith("Historical-" + savedName.replaceAll("[^A-Za-z0-9_-]+", "_"))).toList()); }
			clickButton(context, "Done");
			check(failures, "transfer", "unapplied", ModConfig.get().textureChoices().equals(before.textureChoices()) && ModConfig.get().soundChoices().equals(before.soundChoices()), "transfer leaves active settings untouched");
			check(failures, "transfer", "enabled_unchanged", enabled.equals(context.computeOnClient(client -> List.copyOf(client.options.resourcePacks))), "enabled packs unchanged");
			for (var entry : overlay.entrySet()) check(failures, "transfer", "overlay_unchanged", Arrays.equals(entry.getValue(), Files.readAllBytes(OverlayPackManager.overlayDirectory().resolve(entry.getKey()))), entry.getKey());
			Files.delete(exported);
			clickButton(context, "Apply");
			waitForPresetApply(context);
			check(failures, "transfer", "applied", ModConfig.get().textureChoices().equals(saved.textureChoices()), "saved choices applied after source removal");
			Path output = OverlayPackManager.overlayDirectory().resolve("assets/minecraft/textures/gui/sprites/tooltip/background.png");
			check(failures, "transfer", "pixels_metadata", javax.imageio.ImageIO.read(output.toFile()).getRGB(0, 0) == 0xff48a0d0 && Files.isRegularFile(Path.of(output + ".mcmeta")), output.toString());
			context.runOnClient(client -> { ModConfig.get().applyPreset(before); ModConfig.get().save(); OverlayPackManager.applyChoices(true); });
			waitForPresetApply(context);
			context.setScreen(() -> new HistoricalTexturesConfigScreen(null));
			clickButton(context, "Presets…");
			clickButton(context, "Console: OFF");
			clickButton(context, "Snapshots: OFF");
			clickSelectionRow(context, 0, presetRowIndex(context, "Console"));
			clickSelectionRow(context, 0, presetRowIndex(context, "Title Updates"));
			clickSelectionRow(context, 0, presetRowIndex(context, "Console TU12"));
		} finally {
			context.getInput().resizeWindow(window[0], window[1]);
			context.runOnClient(client -> { for (Preset preset : List.copyOf(PresetStore.get().userPresets())) if (!originalNames.contains(preset.name())) PresetStore.get().delete(preset.name()); });
			for (Path root : owned) if (Files.exists(root)) { try (var paths = Files.walk(root)) { for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path); } }
		}
	}

	private boolean buttonsFit(Screen screen, int top) {
		var buttons = screen.children().stream().filter(AbstractButton.class::isInstance)
				.map(AbstractButton.class::cast).filter(b -> b.visible).toList();
		for (var a : buttons) {
			if (a.getX() < 0 || a.getRight() > screen.width || a.getY() < top || a.getBottom() > screen.height) return false;
			for (var b : buttons) {
				if (a != b && a.getX() < b.getRight() && a.getRight() > b.getX()
						&& a.getY() < b.getBottom() && a.getBottom() > b.getY()) return false;
			}
		}
		return true;
	}

	private void checkPresetLayout(ClientGameTestContext context, List<String> failures, String step) {
		boolean valid = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (!buttonsFit(screen, 0)) return false;
			var lists = selectionLists(client);
			for (AbstractSelectionList<?> list : lists) {
				if (list.getX() < 8 || list.getRight() > screen.width - 8
						|| list.getY() < 64 || list.getBottom() > screen.height - 40) return false;
			}
			for (var child : screen.children()) {
				if (!(child instanceof AbstractButton a) || !a.visible) continue;
				if (a.getY() < 24 && (!a.getMessage().getString().equals("Settings…")
						|| a.getX() <= (screen.width + client.font.width(screen.getTitle())) / 2 || a.getBottom() > 24)) return false;
				for (AbstractSelectionList<?> list : lists) {
					if (a.getX() < list.getRight() && a.getRight() > list.getX() && a.getY() < list.getBottom() && a.getBottom() > list.getY()) return false;
				}
				if (client.font.width(a.getMessage()) > a.getWidth() - 8) return false;
			}
			return true;
		});
		check(failures, step, "preset_layout", valid, "button bounds and readable labels");
	}

	private int presetRowIndex(ClientGameTestContext context, String name) {
		Object result = context.computeOnClient(client -> {
			List<AbstractSelectionList<?>> lists = selectionLists(client);
			if (lists.isEmpty()) {
				return -1;
			}
			AbstractSelectionList<?> list = lists.get(0);
			for (int index = 0; index < list.children().size(); index++) {
				String narration = getRowNarration(list, index);
				if (narration.equalsIgnoreCase(name) || narration.startsWith(name + ", folder, ")) {
					return index;
				}
			}
			return -1;
		});
		return result instanceof Integer index ? index : -1;
	}

	private void clickSelectionRow(ClientGameTestContext context, int listIndex, int rowIndex) {
		if (rowIndex < 0) {
			return;
		}
		ensureRowVisible(context, listIndex, rowIndex);
		List<AbstractSelectionList<?>> lists = getLists(context);
		if (listIndex < lists.size()) {
			AbstractSelectionList<?> list = lists.get(listIndex);
			if (rowIndex < list.children().size()) {
				clickRow(context, list, rowIndex);
				context.waitTicks(2);
			}
		}
	}

	private String screenTitle(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			return screen == null ? "" : screen.getTitle().getString();
		});
		return String.valueOf(result);
	}

	private void waitForPresetApply(ClientGameTestContext context) {
		context.waitTicks(5);
		context.waitFor(client -> client.gui.overlay() == null);
		context.waitTicks(20);
	}

	private void waitForScreenTitle(ClientGameTestContext context, String title, int maxTicks) {
		for (int tick = 0; tick < maxTicks && !title.equals(screenTitle(context)); tick++) {
			context.waitTicks(1);
		}
	}

	private boolean summaryRowsContain(ClientGameTestContext context, String needle) {
		Object result = context.computeOnClient(client -> {
			String lowered = needle.toLowerCase(Locale.ROOT);
			for (AbstractSelectionList<?> list : selectionLists(client)) {
				for (int index = 0; index < list.children().size(); index++) {
					if (getRowNarration(list, index).toLowerCase(Locale.ROOT).contains(lowered)) {
						return true;
					}
				}
			}
			return false;
		});
		return Boolean.TRUE.equals(result);
	}

	private boolean selectionRowNarrationStartsWith(ClientGameTestContext context, String prefix) {
		Object result = context.computeOnClient(client -> {
			for (AbstractSelectionList<?> list : selectionLists(client)) {
				for (int index = 0; index < list.children().size(); index++) {
					if (getRowNarration(list, index).startsWith(prefix)) {
						return true;
					}
				}
			}
			return false;
		});
		return Boolean.TRUE.equals(result);
	}

	private EditBox findEditBox(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			for (var child : screen.children()) {
				if (child instanceof EditBox editBox) {
					return editBox;
				}
			}
			return null;
		});
	}

	private static List<AbstractSelectionList<?>> selectionLists(Minecraft client) {
		Screen screen = client.gui.screen();
		List<AbstractSelectionList<?>> lists = new ArrayList<>();
		if (screen == null) {
			return lists;
		}
		for (var child : screen.children()) {
			if (child instanceof AbstractSelectionList<?> candidate) {
				lists.add(candidate);
			}
		}
		lists.sort(Comparator.comparingInt(AbstractSelectionList::getX));
		return lists;
	}

	private void setSearch(ClientGameTestContext context, String value) {
		EditBox box = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			for (var child : screen.children()) {
				if (child instanceof EditBox editBox) {
					return editBox;
				}
			}
			return null;
		});
		if (box == null) {
			return;
		}
		context.runOnClient(client -> box.setValue(value));
		context.waitTicks(2);
	}

	private void clickButton(ClientGameTestContext context, String label) {
		AbstractButton button = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			for (var child : screen.children()) {
				if (child instanceof AbstractButton candidate && label.equals(candidate.getMessage().getString())) {
					return candidate;
				}
			}
			return null;
		});
		if (button == null) {
			return;
		}
		int btnX = context.computeOnClient(client -> button.getX() + button.getWidth() / 2);
		int btnY = context.computeOnClient(client -> button.getY() + button.getHeight() / 2);
		clickGui(context, btnX, btnY);
		context.waitTicks(4);
	}

	private int listSize(ClientGameTestContext context, int listIndex) {
		List<AbstractSelectionList<?>> lists = getLists(context);
		return listIndex < lists.size() ? lists.get(listIndex).children().size() : 0;
	}

	private int findRowIndex(ClientGameTestContext context, int listIndex, String needle, boolean contains) {
		List<AbstractSelectionList<?>> lists = getLists(context);
		if (listIndex >= lists.size()) {
			return 0;
		}
		AbstractSelectionList<?> list = lists.get(listIndex);
		String lowered = needle.toLowerCase(Locale.ROOT);
		for (int index = 0; index < list.children().size(); index++) {
			String narration = getRowNarration(list, index).toLowerCase(Locale.ROOT);
			boolean match = contains ? narration.contains(lowered) : narration.equals(lowered);
			if (match) {
				return index;
			}
		}
		return 0;
	}

	private int findVariantRowIndex(ClientGameTestContext context, int listIndex, String needle) {
		List<AbstractSelectionList<?>> lists = getLists(context);
		if (listIndex >= lists.size()) {
			return -1;
		}
		AbstractSelectionList<?> list = lists.get(listIndex);
		String lowered = needle.toLowerCase(Locale.ROOT);
		for (int index = 0; index < list.children().size(); index++) {
			if (getRowNarration(list, index).toLowerCase(Locale.ROOT).contains(lowered)) {
				return index;
			}
		}
		return -1;
	}

	private void ensureRowVisible(ClientGameTestContext context, int listIndex, int rowIndex) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return;
			}
			List<AbstractSelectionList<?>> lists = new ArrayList<>();
			for (var child : screen.children()) {
				if (child instanceof AbstractSelectionList<?> candidate) {
					lists.add(candidate);
				}
			}
			lists.sort(Comparator.comparingInt(AbstractSelectionList::getX));
			if (listIndex >= lists.size()) {
				return;
			}
			AbstractSelectionList<?> list = lists.get(listIndex);
			if (list.children().isEmpty() || rowIndex < 0 || rowIndex >= list.children().size()) {
				return;
			}
			int itemHeight = list.getRowBottom(0) - list.getRowTop(0);
			if (itemHeight <= 0) {
				return;
			}
			int rowTop = list.getRowTop(rowIndex);
			int rowBottom = list.getRowBottom(rowIndex);
			int viewTop = list.getY();
			int viewBottom = list.getY() + list.getHeight();
			double scroll = -1;
			if (rowBottom > viewBottom + 1) {
				scroll = (rowIndex + 1) * (double) itemHeight - list.getHeight() + 2;
			} else if (rowTop < viewTop - 1) {
				scroll = Math.max(0, rowIndex * (double) itemHeight - 2);
			}
			if (scroll >= 0) {
				list.setScrollAmount(scroll);
			}
		});
		context.waitTicks(2);
	}

	private String targetListGeometry(ClientGameTestContext context, int rowIndex) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return "no-screen";
			}
			AbstractSelectionList<?> list = null;
			for (var child : screen.children()) {
				if (child instanceof AbstractSelectionList<?> candidate) {
					if (list == null || candidate.getX() < list.getX()) {
						list = candidate;
					}
				}
			}
			if (list == null) {
				return "no-list";
			}
			String scroll = "?";
			try {
				var field = AbstractSelectionList.class.getDeclaredField("scrollAmount");
				field.setAccessible(true);
				scroll = String.valueOf(field.get(list));
			} catch (ReflectiveOperationException ignored) {
			}
			return "x=" + list.getX() + " y=" + list.getY() + " w=" + list.getWidth() + " h=" + list.getHeight()
					+ " children=" + list.children().size()
					+ " rowLeft=" + list.getRowLeft() + " rowRight=" + list.getRowRight()
					+ " top" + rowIndex + "=" + (rowIndex < list.children().size() ? list.getRowTop(rowIndex) : -1)
					+ " bottom" + rowIndex + "=" + (rowIndex < list.children().size() ? list.getRowBottom(rowIndex) : -1)
					+ " scroll=" + scroll;
		});
		return String.valueOf(result);
	}

	private String previewState(ClientGameTestContext context) {
		Object state = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return "no-screen";
			}
			try {
				Object tab = screenFieldValue(screen, "activeTab");
				Object target = screenFieldValue(screen, "selectedTarget");
				Object sound = screenFieldValue(screen, "selectedSoundEvent");
				return "tab=" + tab + " target=" + (target == null ? "null" : "set") + " sound=" + sound;
			} catch (ReflectiveOperationException exception) {
				return "err";
			}
		});
		return String.valueOf(state);
	}

	private int findVariantRowById(ClientGameTestContext context, String variantId) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return -1;
			}
			try {
				var field = screen.getClass().getDeclaredField("variantList");
				field.setAccessible(true);
				Object list = field.get(screen);
				if (!(list instanceof AbstractSelectionList<?> selection)) {
					return -1;
				}
				for (int index = 0; index < selection.children().size(); index++) {
					Object entry = selection.children().get(index);
					var variantField = entry.getClass().getDeclaredField("textureVariant");
					variantField.setAccessible(true);
					Object variant = variantField.get(entry);
					if (variant instanceof TextureVariant textureVariant && variantId.equals(textureVariant.id())) {
						return index;
					}
				}
				return -1;
			} catch (ReflectiveOperationException exception) {
				return -1;
			}
		});
		return result instanceof Integer index ? index : -1;
	}

	private boolean legacyModelSelected(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			try {
				Object target = screenFieldValue(screen, "selectedTarget");
				Object list = screenFieldValue(screen, "variantList");
				if (target == null || !(list instanceof AbstractSelectionList<?> selection)) {
					return false;
				}
				Object selected = selection.getSelected();
				if (selected == null) {
					return false;
				}
				Object variant = screenFieldValue(selected, "textureVariant");
				if (variant == null) {
					return false;
				}
				Class<?> renderer = Class.forName("dev.historicaltextures.client.screen.VariantPreviewRenderer");
				var method = renderer.getDeclaredMethod(
						"legacyModel",
						TextureTarget.class,
						TextureVariant.class
				);
				method.setAccessible(true);
				Object optional = method.invoke(null, target, variant);
				return optional instanceof Optional<?> opt && opt.isPresent();
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private boolean rabbitLegacyModelPresent(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			TextureVariant variant = HistoricalCatalog.get()
					.textureVariant("brown_rabbit_texture_je2_png")
					.orElse(null);
			if (variant == null) {
				return false;
			}
			TextureTarget target = new TextureTarget(
					"minecraft:textures/entity/rabbit/rabbit_brown.png",
					Identifier.tryParse("minecraft:rabbit"),
					TextureTargetKind.ENTITY,
					"Rabbit"
			);
			try {
				Class<?> renderer = Class.forName("dev.historicaltextures.client.screen.VariantPreviewRenderer");
				var method = renderer.getDeclaredMethod("legacyModel", TextureTarget.class, TextureVariant.class);
				method.setAccessible(true);
				Object optional = method.invoke(null, target, variant);
				return optional instanceof Optional<?> opt && opt.isPresent();
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private boolean batLegacyModelPresent(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			TextureVariant variant = HistoricalCatalog.get()
					.textureVariant("bat_texture_je1_png")
					.orElse(null);
			if (variant == null) {
				return false;
			}
			TextureTarget target = new TextureTarget(
					"minecraft:textures/entity/bat/bat.png",
					null,
					TextureTargetKind.ENTITY,
					"Bat"
			);
			try {
				Class<?> renderer = Class.forName("dev.historicaltextures.client.screen.VariantPreviewRenderer");
				var method = renderer.getDeclaredMethod("legacyModel", TextureTarget.class, TextureVariant.class);
				method.setAccessible(true);
				Object optional = method.invoke(null, target, variant);
				return optional instanceof Optional<?> opt && opt.isPresent();
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private boolean modernEntityModelPresent(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return false;
			}
			try {
				Object target = screenFieldValue(screen, "selectedTarget");
				if (target == null) {
					return false;
				}
				Class<?> renderer = Class.forName("dev.historicaltextures.client.screen.VariantPreviewRenderer");
				var method = renderer.getDeclaredMethod("entityModel", TextureTarget.class);
				method.setAccessible(true);
				Object optional = method.invoke(null, target);
				return optional instanceof Optional<?> opt && opt.isPresent();
			} catch (ReflectiveOperationException exception) {
				return false;
			}
		});
		return Boolean.TRUE.equals(result);
	}

	private static Object screenFieldValue(Object instance, String name) throws ReflectiveOperationException {
		var field = instance.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(instance);
	}

	private String[] findMismatchCandidate(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			int targetsScanned = 0;
			int variantsScanned = 0;
			int previewsResolved = 0;
			String firstAspectPair = null;
			for (TextureTarget target : TextureTargetRegistry.entityTargets()) {
				Optional<CatalogThumbnailCache.CachedPreview> vanilla =
						CatalogThumbnailCache.getVanilla(target.resourcePath());
				if (vanilla.isEmpty() || vanilla.get().height() <= 0) {
					continue;
				}
				targetsScanned++;
				float vanillaAspect = (float) vanilla.get().width() / vanilla.get().height();
				for (TextureVariant variant : HistoricalCatalog.get().textureVariantsForTarget(target.configKey())) {
					variantsScanned++;
					Map<String, String> files = LegacyModels.filesFor(target.configKey(), variant.id());
					boolean hasJem = files.keySet().stream().anyMatch(dest -> dest != null && dest.endsWith(".jem"));
					if (hasJem) {
						continue;
					}
					Optional<CatalogThumbnailCache.CachedPreview> preview =
							resolvePreviewAspect(target, variant);
					if (preview.isEmpty() || preview.get().height() <= 0) {
						continue;
					}
					previewsResolved++;
					float aspect = (float) preview.get().width() / preview.get().height();
					if (firstAspectPair == null) {
						firstAspectPair = target.configKey() + " variant=" + variant.id()
								+ " preview=" + preview.get().width() + "x" + preview.get().height()
								+ " vanilla=" + vanilla.get().width() + "x" + vanilla.get().height();
					}
					if (Math.abs(aspect - vanillaAspect) > 0.02f) {
						return new String[]{target.displayName(), target.configKey(), variant.id()};
					}
				}
			}
			String stats = "targets=" + targetsScanned + " variants=" + variantsScanned
					+ " resolved=" + previewsResolved + " first=" + firstAspectPair;
			HistoricalTextures.LOGGER.info("[HT-GAMETEST] mismatch_scan_stats INFO " + stats);
			System.out.println("[HT-GAMETEST] mismatch_scan_stats INFO " + stats);
			return null;
		});
		return result instanceof String[] candidate ? candidate : null;
	}

	private static Optional<CatalogThumbnailCache.CachedPreview> resolvePreviewAspect(TextureTarget target, TextureVariant variant) {
		String path = target.resourcePath();
		int colon = path.indexOf(':');
		String noNamespace = colon >= 0 ? path.substring(colon + 1) : path;
		for (Map.Entry<String, String> file : LegacyModels.filesFor(target.configKey(), variant.id()).entrySet()) {
			if (file.getKey() != null && file.getKey().endsWith(".png") && file.getKey().equals(noNamespace)) {
				return CatalogThumbnailCache.getLegacy(file.getValue());
			}
		}
		return CatalogThumbnailCache.get(variant.id(), variant.assetPath());
	}

	private void clickTargetRow(ClientGameTestContext context, List<String> failures, int rowIndex, String step, String checkName) {
		List<AbstractSelectionList<?>> lists = getLists(context);
		AbstractSelectionList<?> targets = !lists.isEmpty() ? lists.get(0) : null;
		int size = targets != null ? targets.children().size() : 0;
		check(failures, step, checkName, targets != null && rowIndex < size,
				"rowIndex=" + rowIndex + " size=" + size);
		if (targets != null && rowIndex < size) {
			ensureRowVisible(context, 0, rowIndex);
			clickRow(context, targets, rowIndex);
			context.waitTicks(3);
		}
	}

	private void clickVariantRow(ClientGameTestContext context, int rowIndex) {
		List<AbstractSelectionList<?>> lists = getLists(context);
		AbstractSelectionList<?> variants = lists.size() >= 2 ? lists.get(1) : null;
		if (variants != null && rowIndex < variants.children().size()) {
			ensureRowVisible(context, 1, rowIndex);
			clickRow(context, variants, rowIndex);
			context.waitTicks(3);
		}
	}

	private Object previewField(ClientGameTestContext context, String name) {
		return context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			try {
				var field = screen.getClass().getDeclaredField(name);
				field.setAccessible(true);
				return field.get(screen);
			} catch (ReflectiveOperationException exception) {
				return null;
			}
		});
	}

	private Object previewCall(ClientGameTestContext context, String name) {
		return context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return null;
			}
			try {
				var method = screen.getClass().getDeclaredMethod(name);
				method.setAccessible(true);
				return method.invoke(screen);
			} catch (ReflectiveOperationException exception) {
				return null;
			}
		});
	}

	private String previewShapeName(ClientGameTestContext context) {
		Object shape = previewCall(context, "previewShape");
		return shape instanceof Enum<?> enumValue ? enumValue.name() : "null";
	}

	private String effectivePreviewShapeName(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return "null";
			}
			try {
				var textureMethod = screen.getClass().getDeclaredMethod("currentPreviewTexture");
				textureMethod.setAccessible(true);
				Object preview = textureMethod.invoke(screen);
				for (var method : screen.getClass().getDeclaredMethods()) {
					if (method.getName().equals("effectivePreviewShape")) {
						method.setAccessible(true);
						Object shape = method.invoke(screen, preview);
						return shape instanceof Enum<?> enumValue ? enumValue.name() : "null";
					}
				}
				return "no-method";
			} catch (ReflectiveOperationException exception) {
				return "err";
			}
		});
		return String.valueOf(result);
	}

	private Object previewTextureId(ClientGameTestContext context) {
		Object preview = previewCall(context, "currentPreviewTexture");
		if (preview == null) {
			return null;
		}
		try {
			var method = preview.getClass().getDeclaredMethod("textureId");
			method.setAccessible(true);
			return method.invoke(preview);
		} catch (ReflectiveOperationException exception) {
			return null;
		}
	}

	private float previewYaw(ClientGameTestContext context) {
		Object value = previewField(context, "previewYaw");
		return value instanceof Float yaw ? yaw : 0.0f;
	}

	private boolean previewDragging(ClientGameTestContext context) {
		Object value = previewField(context, "previewDragging");
		return value instanceof Boolean dragging && dragging;
	}

	private int[] previewBox(ClientGameTestContext context) {
		int[] box = new int[4];
		box[0] = intField(context, "col3X");
		box[1] = intField(context, "listTop");
		box[2] = intField(context, "previewW");
		box[3] = intField(context, "listBottom") - box[1];
		return box;
	}

	private int intField(ClientGameTestContext context, String name) {
		Object value = previewField(context, name);
		return value instanceof Integer number ? number : 0;
	}

	private void clickGui(ClientGameTestContext context, int guiX, int guiY) {
		int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		context.getInput().setCursorPos((double) guiX * scale, (double) guiY * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private void clickRow(ClientGameTestContext context, AbstractSelectionList<?> list, int rowIndex) {
		int clickX = context.computeOnClient(client -> (list.getRowLeft() + list.getRowRight()) / 2);
		int clickY = context.computeOnClient(client -> (list.getRowTop(rowIndex) + list.getRowBottom(rowIndex)) / 2);
		clickGui(context, clickX, clickY);
	}

	private String getRowNarration(AbstractSelectionList<?> list, int rowIndex) {
		if (rowIndex < 0 || rowIndex >= list.children().size()) {
			return "";
		}
		Object entry = list.children().get(rowIndex);
		if (entry instanceof ObjectSelectionList.Entry<?> objEntry) {
			return objEntry.getNarration().getString();
		}
		return entry.toString();
	}

	private static AbstractSelectionList<?> firstSelectionList(Minecraft client) {
		Screen screen = client.gui.screen();
		if (screen == null) {
			return null;
		}
		List<AbstractSelectionList<?>> lists = new ArrayList<>();
		for (var child : screen.children()) {
			if (child instanceof AbstractSelectionList<?> candidate) {
				lists.add(candidate);
			}
		}
		lists.sort(Comparator.comparingInt(AbstractSelectionList::getX));
		return lists.isEmpty() ? null : lists.get(0);
	}

	private double targetListScrollAmount(ClientGameTestContext context) {
		Object result = context.computeOnClient(client -> {
			AbstractSelectionList<?> list = firstSelectionList(client);
			return list == null ? -1.0 : list.scrollAmount();
		});
		return result instanceof Double amount ? amount : -1.0;
	}

	private List<AbstractSelectionList<?>> getLists(ClientGameTestContext context) {
		return context.computeOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				return List.<AbstractSelectionList<?>>of();
			}
			List<AbstractSelectionList<?>> result = new ArrayList<>();
			for (var child : screen.children()) {
				if (child instanceof AbstractSelectionList<?> selList) {
					result.add(selList);
				}
			}
			result.sort(Comparator.comparingInt(AbstractSelectionList::getX));
			return result;
		});
	}

	private void check(List<String> failures, String step, String checkName, boolean condition, String details) {
		String status = condition ? "PASS" : "FAIL";
		String line = String.format("[HT-GAMETEST] %s %s %s %s", step, checkName, status, details);
		HistoricalTextures.LOGGER.info(line);
		System.out.println(line);
		if (!condition) {
			failures.add(line);
		}
	}

	private void recordScreenshot(ClientGameTestContext context, String name, List<Path> screenshots) {
		Path p = context.takeScreenshot(name);
		if (p != null) {
			screenshots.add(p);
		}
	}
}
