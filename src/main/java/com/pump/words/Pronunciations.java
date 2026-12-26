package com.pump.words;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * How words sound, according to "pronunciations.txt". This is for making puzzles, so it
 * only knows words that a game can ask for, and not even all of those.
 */
public final class Pronunciations {
	/** The vowel patterns of each word, in lower case. */
	private static final Map<String, Set<String>> VOWEL_PATTERNS = read();

	private Pronunciations() {
	}

	public static boolean isKnown(String word) {
		return VOWEL_PATTERNS.containsKey(word);
	}

	/**
	 * Whether two lower case words have different vowel patterns: a different stressed
	 * vowel, or different syllables. For example "major" and "manor" do. If a word has
	 * several pronunciations, then all of them have to be different.
	 */
	public static boolean isVowelPatternDifferent(String word1, String word2) {
		return isKnown(word1) && isKnown(word2)
				&& Collections.disjoint(VOWEL_PATTERNS.get(word1), VOWEL_PATTERNS.get(word2));
	}

	private static Map<String, Set<String>> read() {
		InputStream in = Pronunciations.class.getResourceAsStream("pronunciations.txt");
		if (in == null)
			throw new IllegalStateException("missing resource: pronunciations.txt");
		Map<String, Set<String>> patterns = new HashMap<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			reader.lines().filter(line -> !line.startsWith("#")).forEach(line -> {
				String[] parts = line.split(" ", 2);
				patterns.computeIfAbsent(parts[0], k -> new HashSet<>()).add(getVowelPattern(parts[1]));
			});
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return patterns;
	}

	/** Keep the stressed vowels, and replace each weak one with "-" because those sound alike. */
	private static String getVowelPattern(String sounds) {
		StringBuilder pattern = new StringBuilder();
		for (String sound : sounds.split(" ")) {
			if ("aeiou".indexOf(sound.charAt(0)) != -1)
				pattern.append(sound.endsWith("1") ? sound : "-").append(' ');
		}
		return pattern.toString();
	}
}
