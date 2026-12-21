package dev.historicaltextures.pack;

import com.google.gson.JsonObject;
import dev.historicaltextures.catalog.LegacyChest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class LegacyChestPack {
	private LegacyChestPack() {}

	static void write(Path assets) throws IOException {
		JsonObject variants = new JsonObject();
		List<String> facing = List.of("north", "east", "south", "west");
		for (String type : List.of("single", "left", "right")) {
			String model = "block/legacy_chest_" + type;
			var textures = new JsonObject();
			textures.addProperty("particle", "minecraft:" + LegacyChest.PREFIX + "side");
			for (String face : List.of("up", "down", "north", "south", "east", "west")) {
				textures.addProperty(face, "minecraft:" + LegacyChest.face(type, face));
			}
			var cube = new JsonObject();
			cube.addProperty("parent", "minecraft:block/cube");
			cube.add("textures", textures);
			writeJson(assets, "models/" + model, cube);
			for (int rotation = 0; rotation < facing.size(); rotation++) {
				var variant = new JsonObject();
				variant.addProperty("model", "minecraft:" + model);
				variant.addProperty("y", rotation * 90);
				variants.add("facing=" + facing.get(rotation) + ",type=" + type, variant);
			}
		}
		var states = new JsonObject();
		states.add("variants", variants);
		writeJson(assets, "blockstates/chest", states);
		var item = new JsonObject();
		var model = new JsonObject();
		model.addProperty("type", "minecraft:model");
		model.addProperty("model", "minecraft:block/legacy_chest_single");
		item.add("model", model);
		writeJson(assets, "items/chest", item);
	}

	private static void writeJson(Path assets, String path, JsonObject object) throws IOException {
		Path file = assets.resolve(path + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, object.toString());
	}
}
