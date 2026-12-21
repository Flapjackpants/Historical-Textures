package dev.historicaltextures.indexer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpawnEggHistoryTest {
	@Test
	void fillsOnlyMatchingJavaRevisionsAndKeepsEditionDatesSeparate() {
		JsonArray variants = new JsonArray();
		var cow = add(variants, "cow", "JE2", "", "0.7.0");
		var bat = add(variants, "bat", "JE1", "", "0.11.0");
		var bee = add(variants, "bee", "JE2", "", "1.15.0.56");
		var unknown = add(variants, "cow", "JE7", "", "1.21.70");
		var bedrock = add(variants, "cow", "BE1", "", "0.7.0");
		var dated = add(variants, "pig", "JE2", "1.1", "0.7.0");

		SpawnEggHistory.fillJavaVersions(variants);

		assertEquals("12w01a", cow.get("javaVersion").getAsString());
		assertEquals("0.7.0", cow.get("bedrockVersion").getAsString());
		assertEquals("12w01a / 0.7.0", cow.get("displayVersion").getAsString());
		assertEquals("12w38a", bat.get("javaVersion").getAsString());
		assertEquals("19w41a", bee.get("javaVersion").getAsString());
		assertEquals("", unknown.get("javaVersion").getAsString());
		assertEquals("", bedrock.get("javaVersion").getAsString());
		assertEquals("1.1", dated.get("javaVersion").getAsString());
	}

	@Test
	void aliasesShareOnlyTheDateForTheSameMobAndJavaRevision() {
		JsonArray variants = new JsonArray();
		var alias = add(variants, "pillager", "JE2", "", "1.21.70");
		var differentMob = add(variants, "ravager", "JE2", "", "1.21.70");
		add(variants, "pillager", "JE2", "25w08a", "");

		SpawnEggHistory.fillJavaVersions(variants);

		assertEquals("25w08a / 1.21.70", alias.get("displayVersion").getAsString());
		assertEquals("", differentMob.get("javaVersion").getAsString());
	}

	private static JsonObject add(JsonArray variants, String mob, String tag, String java, String bedrock) {
		JsonObject variant = new JsonObject();
		JsonArray targets = new JsonArray();
		targets.add("minecraft:textures/item/" + mob + "_spawn_egg.png");
		variant.add("targets", targets);
		JsonArray tags = new JsonArray();
		tags.add(tag);
		variant.add("textureTags", tags);
		variant.addProperty("javaVersion", java);
		variant.addProperty("bedrockVersion", bedrock);
		variants.add(variant);
		return variant;
	}
}
