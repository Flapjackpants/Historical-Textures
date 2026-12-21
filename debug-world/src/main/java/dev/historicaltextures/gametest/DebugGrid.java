package dev.historicaltextures.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import dev.historicaltextures.HistoricalTextures;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Check the 26.4 debug generator against the registries, without placing blocks or spawning entities. */
final class DebugGrid {
	private final ClientGameTestContext context;
	private final TestSingleplayerContext world;
	private final Path output;
	private final List<String> issues;
	private record Camera(double x, double y, double z, int yaw, int pitch) {}
	private final Map<String, Camera> cameras = new HashMap<>();

	DebugGrid(ClientGameTestContext context, TestSingleplayerContext world, Path output, List<String> issues) {
		this.context = context;
		this.world = world;
		this.output = output;
		this.issues = issues;
	}

	String inspect() throws IOException {
		String entities = entities();
		HistoricalTextures.LOGGER.info("[HT-DEBUG] {}", entities);
		String blocks = blocks();
		if (Boolean.parseBoolean(System.getenv("HT_DEBUG_REVIEW"))) review();
		return blocks + "\n" + entities + ", " + cameras.size() + " screenshots";
	}

	private record Cell(BlockPos pos, BlockState expected, BlockState actual) {}

	// Chunk postprocessing updates the two unsupported mushrooms even with ticks frozen.
	private boolean removedByGenerator(Cell cell) {
		if (!(cell.expected.getBlock() instanceof MushroomBlock) || !cell.actual.isAir()) return false;
		return world.getServer().computeOnServer(server -> {
			var level = server.overworld();
			return level.getBlockState(cell.pos) == cell.actual
					&& cell.pos.equals(cell.expected.getPostProcessPos(level, cell.pos))
					&& !cell.expected.canSurvive(level, cell.pos)
					&& Block.updateFromNeighbourShapes(cell.expected, level, cell.pos) == cell.actual;
		});
	}

	// Vanilla orders states by block registry, then by StateDefinition. Each cell is two blocks wide.
	private String blocks() throws IOException {
		var states = BuiltInRegistries.BLOCK.stream().flatMap(b -> b.getStateDefinition().getPossibleStates().stream()).toList();
		int width = (int) Math.ceil(Math.sqrt(states.size()));
		int rows = Math.ceilDiv(states.size(), width);
		int checked = 0, matched = 0, removed = 0;
		try (var index = Files.newBufferedWriter(output.resolve("blocks.tsv"))) {
			index.write("screenshot\tx\ty\tz\texpected\tactual\tresult\n");
			for (int x = 0; x < rows; x += 20) {
				for (int z = 0; z < width; z += 12) {
					int x0 = x, z0 = z, x1 = Math.min(rows, x + 20), z1 = Math.min(width, z + 12);
					if (x0 * width + z0 >= states.size()) break;
					String name = "blocks-" + x + "-" + z + ".png";
					var camera = new Camera(x0 + x1 + 0.5, 92.5, z0 + z1 + 12.0, 180, 68);
					look(camera);
					var cells = context.computeOnClient(client -> {
						var tile = new ArrayList<Cell>();
						var models = client.getModelManager().getBlockStateModelSet();
						for (int i = x0; i < x1; i++) for (int j = z0; j < z1; j++) {
							if (i * width + j >= states.size()) break;
							var pos = new BlockPos(2 * i + 1, DebugLevelSource.HEIGHT, 2 * j + 1);
							var expected = states.get(i * width + j);
							if (expected.getRenderShape() == RenderShape.MODEL && models.get(expected) == models.missingModel()) {
								issues.add(pos + " missing baked model for " + expected);
							}
							tile.add(new Cell(pos, expected, client.level.getBlockState(pos)));
						}
						return tile;
					});
					capture(name, camera);
					for (var cell : cells) {
						String result;
						if (cell.actual == cell.expected) {
							result = "match";
							matched++;
						} else if (removedByGenerator(cell)) {
							result = "removed by vanilla postprocessing";
							removed++;
						} else {
							result = "mismatch";
							issues.add(cell.pos + " expected " + cell.expected + ", got " + cell.actual);
						}
						var pos = cell.pos;
						index.write(name + "\t" + pos.getX() + "\t" + pos.getY() + "\t" + pos.getZ()
								+ "\t" + cell.expected + "\t" + cell.actual + "\t" + result + "\n");
					}
					checked += cells.size();
				}
				index.flush();
				HistoricalTextures.LOGGER.info("[HT-DEBUG] {} / {} block states, {} issues", checked, states.size(), issues.size());
			}
		}
		if (checked != states.size()) issues.add("Incomplete block grid: " + checked + " of " + states.size());
		return checked + " block cells, " + matched + " matched, " + removed + " removed by vanilla postprocessing";
	}

	private record Subject(int id, Vec3 pos, boolean upper, boolean baby, boolean hasBaby) {}

	private int inspectCell(EntityType<?> type, int x, int z, String name, List<String> lines) {
		var subjects = world.getServer().computeOnServer(server -> {
			var found = new ArrayList<Subject>();
			for (var entity : server.overworld().getAllEntities()) {
				// Hanging entities and shulkers snap to the block face or center after generation.
				if (entity.getType() != type || entity.isSpectator()
						|| Math.abs(entity.getX() - x) >= 2 || Math.abs(entity.getZ() - z) >= 2) continue;
				boolean upper = Math.abs(entity.getY() - 76) < 2;
				if (!upper && Math.abs(entity.getY() - 70) >= 2) issues.add("Wrong debug height for " + type);
				boolean baby = entity instanceof AgeableMob ageable && ageable.isBaby();
				// Vanilla creates a second trader at Y=76, but it remains an adult.
				if (baby != (upper && type != EntityTypes.WANDERING_TRADER)) issues.add("Wrong age for " + type);
				if (upper && entity instanceof AgeableMob ageable && !ageable.isAgeLocked()) issues.add("Unlocked age for " + type);
				if (entity instanceof Mob mob && !mob.isNoAi()) issues.add("Active AI for " + type);
				found.add(new Subject(entity.getId(), entity.position(), upper, baby,
						entity instanceof AgeableMob ageable && ageable.canBeABaby()));
			}
			return found;
		});
		String key = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
		if (subjects.isEmpty()) {
			lines.add(name + "\t" + x + "\t-\t" + z + "\t" + key + (type.canSerialize() ? "\tmissing" : "\tnonpersistent"));
			if (type.canSerialize()) issues.add("Empty debug cell for " + key);
			return 0;
		}
		long upper = subjects.stream().filter(Subject::upper).count();
		if (subjects.size() - upper != 1) issues.add("Expected one base entity for " + key);
		if (upper != (subjects.stream().anyMatch(Subject::hasBaby) ? 1 : 0)) {
			issues.add("Wrong upper entity count for " + key + ": " + upper);
		}
		context.runOnClient(client -> {
			for (var subject : subjects) {
				var entity = client.level.getEntity(subject.id());
				String variant = subject.baby ? "baby" : subject.upper ? "upper adult" : "base";
				if (type == EntityTypes.MARKER) {
					if (entity != null) issues.add("Server marker sent to client");
					variant = "server only";
				} else if (entity == null || entity.getType() != type || client.getEntityRenderDispatcher().getRenderer(entity) == null) {
					issues.add("Missing client entity or renderer for " + key);
				} else if (entity instanceof AgeableMob ageable && ageable.isBaby() != subject.baby) {
					issues.add("Client age disagrees with server for " + key);
				}
				var pos = subject.pos;
				lines.add(name + "\t" + pos.x() + "\t" + pos.y() + "\t" + pos.z() + "\t" + key + "\t" + variant);
			}
		});
		return subjects.size();
	}

	// Native entities face south, eight blocks apart in the negative quadrant.
	private String entities() throws IOException {
		var types = BuiltInRegistries.ENTITY_TYPE.stream().toList();
		int width = (int) Math.ceil(Math.sqrt(types.size()));
		int rows = Math.ceilDiv(types.size(), width);
		var lines = new ArrayList<String>();
		lines.add("screenshot\tx\ty\tz\tentity\tvariant");
		int total = 0;
		for (int z = 0; z < width; z++) {
			for (int x = 0; x < rows; x += 2) {
				if (x * width + z >= types.size()) break;
				String name = "entities-" + x + "-" + z + ".png";
				int count = (x + 1) * width + z < types.size() ? 2 : 1;
				var camera = entityCamera(-8 * (x + 1) - 4 * (count - 1), -8 * (z + 1),
						types.get(x * width + z), types.get((x + count - 1) * width + z));
				look(camera);
				for (int i = x; i < x + count; i++) {
					total += inspectCell(types.get(i * width + z), -8 * (i + 1), -8 * (z + 1), name, lines);
				}
				capture(name, camera);
			}
		}
		Files.write(output.resolve("entities.tsv"), lines);
		long babies = lines.stream().filter(line -> line.endsWith("\tbaby")).count();
		if (babies == 0) issues.add("No baby entities in the debug world");
		return types.size() + " entity cells, " + total + " server entities including " + babies + " babies";
	}

	// Keep oversized mobs in frame and clear the dragon's wings in the following row.
	private static Camera entityCamera(int x, int z, EntityType<?> first, EntityType<?> last) {
		var pair = List.of(first, last);
		if (pair.contains(EntityTypes.ENDER_DRAGON)) return new Camera(x, 82, z - 17, 0, 34);
		if (pair.contains(EntityTypes.ENDER_PEARL)) return new Camera(x, 77, z + 6, 180, 51);
		if (pair.contains(EntityTypes.GIANT)) return new Camera(x, 83, z + 17, 180, 27);
		// Look between the two cells of the preceding row so its ghast cannot hide the happy ghast.
		if (pair.contains(EntityTypes.HAPPY_GHAST)) return new Camera(x - 1.75, 71.6, z + 6.75, 198, 4);
		if (pair.contains(EntityTypes.GHAST)) return new Camera(x, 76.5, z + 11, 180, 27);
		return new Camera(x, 72.25, z + 7.25, 180, 0);
	}

	private void look(Camera camera) {
		world.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %d %d",
				camera.x, camera.y, camera.z, camera.yaw, camera.pitch));
		context.waitFor(client -> client.player.distanceToSqr(camera.x, camera.y, camera.z) < 0.01);
		context.waitTicks(3);
		world.getConnection().waitForChunksRender();
	}

	private void capture(String name, Camera camera) throws IOException {
		Path file = output.resolve(name);
		Files.copy(context.takeScreenshot("debug-" + name.substring(0, name.length() - 4)), file);
		// State and renderer checks can pass even when the screenshot contains only the clear color.
		try (var stream = Files.newInputStream(file); var image = NativeImage.read(stream)) {
			if (isBlank(image)) issues.add("Blank screenshot: " + name);
		}
		cameras.put(name, camera);
	}

	private static boolean isBlank(NativeImage image) {
		int first = image.getPixel(0, 0);
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if (image.getPixel(x, y) != first) return false;
			}
		}
		return true;
	}

	private void review() throws IOException {
		Path command = output.resolve("verdict.txt");
		Path current = output.resolve("current.txt");
		String help = "Use view <screenshot.png>, issue <description> or done";
		HistoricalTextures.LOGGER.info("[HT-DEBUG] Waiting for review in {}. {}", command, help);
		String status = help;
		while (true) {
			Files.writeString(current, status + "\n" + String.join("\n", issues));
			while (!Files.isRegularFile(command) || Files.size(command) == 0) context.waitTicks(2);
			String text = Files.readString(command).strip();
			Files.delete(command);
			if (text.equals("done")) break;
			if (text.startsWith("view ") && cameras.containsKey(text.substring(5))) {
				look(cameras.get(text.substring(5)));
				status = text;
			} else if (text.startsWith("issue ")) {
				issues.add("Reviewer: " + text.substring(6));
				status = "Recorded finding";
			} else {
				status = "Unknown command. " + help;
			}
		}
		Files.delete(current);
	}
}
