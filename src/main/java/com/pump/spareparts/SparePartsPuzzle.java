package com.pump.spareparts;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import com.pump.words.Pronunciations;
import com.pump.words.WordList;

/**
 * One puzzle: every letter of the source word is placed on top of a letter in one of the
 * other words, to turn those into new words. The first word has 1 letter replaced, and
 * the second and third words have 2 letters replaced. The player isn't told which is
 * which: {@link SparePartsGame} shuffles the words.
 * <p>
 * A letter can go in any column, but it has to cover a different letter.
 * <p>
 * As text a puzzle is "source,word word word,answer answer answer". This is all lower case,
 * except for the replaced letters in the answers.
 *
 * @param source  the word to take apart.
 * @param words   the three words to put letters on.
 * @param answers the three words that makes, where only the replaced letters are upper case.
 */
public record SparePartsPuzzle(String source, List<String> words, List<String> answers) {
	public static final int WORD_LENGTH = 5;
	/** How many letters are replaced in each word. */
	static final List<Integer> REPLACEMENT_COUNTS = List.of(1, 2, 2);
	/** The most letters that can be replaced in any word. */
	public static final int MAX_REPLACEMENTS = 2;

	public SparePartsPuzzle {
		words = List.copyOf(words);
		answers = List.copyOf(answers);
	}

	/** Read every puzzle for a level. The levels are independent, so they can use the same words. */
	public static List<SparePartsPuzzle> readAll(Level level) {
		InputStream in = SparePartsPuzzle.class.getResourceAsStream(level.getFileName());
		if (in == null)
			throw new IllegalStateException("missing resource: " + level.getFileName());
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			return reader.lines().map(SparePartsPuzzle::parse).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Read a puzzle from the text that {@link #toString()} writes. */
	public static SparePartsPuzzle parse(String line) {
		String[] parts = line.split(",", -1);
		if (parts.length != 3)
			throw new IllegalArgumentException(line);
		return new SparePartsPuzzle(parts[0], List.of(parts[1].split(" ")), List.of(parts[2].split(" ")));
	}

	@Override
	public String toString() {
		return source + "," + String.join(" ", words) + "," + String.join(" ", answers);
	}

	/**
	 * Return a description of what's wrong with this puzzle, or null if it's good. A good
	 * puzzle only uses familiar words, doesn't repeat any of them, and has one solution
	 * even if obscure words are allowed and any of the words could be the one that has 1
	 * letter replaced. Taking apart any other word never works, because the player might not
	 * know which one is the source. It's also hard: at least one word has to have a different vowel pattern
	 * once it's changed.
	 */
	public String getProblem() {
		List<String> all = new ArrayList<>(words);
		all.add(source);
		answers.forEach(answer -> all.add(answer.toLowerCase()));
		for (String word : all) {
			if (!isAnswer(word))
				return "not a familiar word: " + word;
		}
		if (all.size() != 7 || new HashSet<>(all).size() != 7)
			return "expected 7 different words";
		if (answers.get(0).chars().filter(Character::isUpperCase).count() != REPLACEMENT_COUNTS.get(0))
			return "the first word should have 1 letter replaced";
		if (answers.stream().anyMatch(answer -> isFinalYMoved(source, answer)))
			return "the Y at the end of " + source + " goes at the end of another word";
		if (IntStream.range(0, words.size()).noneMatch(
				i -> Pronunciations.isVowelPatternDifferent(words.get(i), answers.get(i).toLowerCase())))
			return "every word may sound too similar";
		List<List<String>> solutions = solve(source, words, SparePartsPuzzle::isWord);
		if (!solutions.equals(List.of(answers)))
			return "expected one solution, but found " + solutions;
		for (int i = 0; i < words.size(); i++) {
			List<String> others = new ArrayList<>(words);
			String otherSource = others.set(i, source);
			if (!solve(otherSource, others, SparePartsPuzzle::isWord).isEmpty())
				return "can also be solved by taking apart " + otherSource;
		}
		return null;
	}

	/**
	 * Whether the source word ends in Y, and that goes at the end of another word. That's
	 * too easy to see, like when "shine" turns into "shiny".
	 */
	static boolean isFinalYMoved(String source, String answer) {
		return source.endsWith("y") && answer.endsWith("Y");
	}

	/**
	 * Return every way to use all the letters in the source word, without replacing more than
	 * 2 letters in any word.
	 *
	 * @param filter decides which words are allowed.
	 */
	static List<List<String>> solve(String source, List<String> words, Predicate<String> filter) {
		// a set, because a source word that repeats a letter can reach the same solution twice
		Set<List<String>> solutions = new HashSet<>();
		// five letters only fit if one word gets 1 and the others get 2
		for (int single = 0; single < words.size(); single++) {
			for (Overlay first : getOverlays(source, words.get(0), single == 0 ? 1 : 2, filter)) {
				for (Overlay second : getOverlays(first.unused, words.get(1), single == 1 ? 1 : 2, filter)) {
					for (Overlay third : getOverlays(second.unused, words.get(2), single == 2 ? 1 : 2, filter))
						solutions.add(List.of(first.text, second.text, third.text));
				}
			}
		}
		return List.copyOf(solutions);
	}

	/**
	 * A word with some letters replaced.
	 *
	 * @param text   the new word, where the replaced letters are upper case.
	 * @param unused the letters that are still available.
	 */
	record Overlay(String text, String unused) {
	}

	/** Return every allowed word that replacing a number of letters can make. */
	static List<Overlay> getOverlays(String letters, String word, int count, Predicate<String> filter) {
		List<Overlay> results = new ArrayList<>();
		addOverlays(letters, word, 0, count, filter, results);
		return results;
	}

	private static void addOverlays(String letters, String text, int column, int count, Predicate<String> filter,
			List<Overlay> results) {
		if (count == 0) {
			if (filter.test(text.toLowerCase()))
				results.add(new Overlay(text, letters));
			return;
		}
		for (int c = column; c <= WORD_LENGTH - count; c++) {
			for (int i = 0; i < letters.length(); i++) {
				if (letters.charAt(i) == text.charAt(c))
					continue;
				String replaced = text.substring(0, c) + Character.toUpperCase(letters.charAt(i)) + text.substring(c + 1);
				addOverlays(letters.substring(0, i) + letters.substring(i + 1), replaced, c + 1, count - 1, filter,
						results);
			}
		}
	}

	static boolean isWord(String word) {
		return WordList.isWord(word.toUpperCase());
	}

	static boolean isAnswer(String word) {
		return WordList.isAnswer(word.toUpperCase());
	}
}
