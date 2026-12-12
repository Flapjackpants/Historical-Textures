package dev.historicaltextures.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoricalVersionTest {
	@Test
	void canonicalizesEraAliasesAndFamilies() {
		for (String alias : List.of("a1.2.6", "v1.2.6", "Alpha 1.2.6", "Alpha v1.2.6")) {
			var version = HistoricalVersion.parse(alias).orElseThrow();
			assertEquals("Alpha v1.2.6", version.id());
			assertEquals("Alpha 1.2.6", version.label());
			assertEquals(HistoricalVersion.Era.ALPHA, version.era());
			assertEquals("1.2", version.family());
		}
		assertEquals("Beta 1.7.3", HistoricalVersion.parse("b1.7.3").orElseThrow().id());
		assertEquals("Beta 1.2_01", HistoricalVersion.parse("Beta 1.2_01").orElseThrow().id());
		assertEquals("0.0.14a", HistoricalVersion.parse("Classic c0.0.14a").orElseThrow().id());
		assertEquals("0.0", HistoricalVersion.parse("c0.0.14a").orElseThrow().family());
		assertEquals("1.8", HistoricalVersion.parse("1.8.9").orElseThrow().family());
		assertEquals("0.30", HistoricalVersion.parse("c0.30a").orElseThrow().family());
		assertEquals("Alpha v1.0.17_04", HistoricalVersion.parse("a1.0.17_04").orElseThrow().id());
		assertTrue(HistoricalVersion.orderOf("a1.0.17") < HistoricalVersion.orderOf("a1.0.17_04"));
	}

	@Test
	void ordersBuildsAndMarksPreviews() {
		List<String> chain = List.of("rd-132328", "0.0.14a", "20100130", "20100618", "a1.2.6",
				"b1.7.3", "Beta 1.9 Prerelease 3", "1.0", "14w32a", "14w32b", "14w34a",
				"1.8-pre1", "1.8-pre2", "1.8-rc1", "1.8", "1.8.9", "24w44a", "1.21.4",
				"25w02a", "1.21.5", "26.1-snapshot-1", "26.1-snapshot-2", "26.1-pre-1", "26.1-rc-1", "26.1");
		for (int i = 1; i < chain.size(); i++) {
			assertTrue(HistoricalVersion.orderOf(chain.get(i - 1)) < HistoricalVersion.orderOf(chain.get(i)), chain.get(i));
		}
		for (String value : List.of("14w32a", "1.8-pre1", "1.8 rc1", "26.1-snapshot-1", "Beta 1.9 Prerelease 3")) {
			assertTrue(HistoricalVersion.parse(value).orElseThrow().snapshot(), value);
		}
		assertEquals("1.21", HistoricalVersion.parse("25w02a").orElseThrow().family());
		assertFalse(HistoricalVersion.parse("1.8.9").orElseThrow().snapshot());
		assertTrue(HistoricalVersion.parse("20100130").isEmpty());
	}

	@Test
	void rejectsUnknownAmbiguousAndOverflowInputs() {
		for (String value : List.of("", "1.8 – 1.9", "1.8/1.9", "pre1", "preview", "1.8 Preview", "BE 1.8",
				"1.22", "27.1", "26.4", "27w01a", "14w00a", "14w54a", "14w32", "1.8junk",
				"99999999999999999999.8", "1.8-pre99999999999999999", "Classic garbage", "20109999", "1.08")) {
			assertTrue(HistoricalVersion.parse(value).isEmpty(), value);
			assertEquals(-1, HistoricalVersion.orderOf(value), value);
		}
		assertEquals(-1, HistoricalVersion.orderOf(null));
	}

	@Test
	void preservesAllLegacyCutoffs() {
		for (String label : List.of("Alpha v1.2.6", "Beta 1.7.3", "1.2.5", "1.4.7", "1.6.4", "1.8.9", "1.12.2", "1.13.2")) {
			assertEquals(label, HistoricalVersion.parse(label).orElseThrow().id());
		}
	}
}
