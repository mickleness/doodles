package com.pump.words;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The five-letter words our games know, all in upper case. Games only ask for the
 * familiar words in "answers.txt";
 * "enable1_5_letter_words.txt" lists every word (including obscure ones) that is
 * accepted as a guess.
 */
public final class WordList {
	private static final List<String> ANSWERS = read("/com/pump/words/answers.txt");
	private static final Set<String> ANSWER_SET = Set.copyOf(ANSWERS);
	private static final Set<String> ACCEPTED = new HashSet<>(ANSWERS);
	static {
		ACCEPTED.addAll(read("/com/pump/words/enable1_5_letter_words.txt"));
	}

	private WordList() {
	}

	public static boolean isWord(String word) {
		return ACCEPTED.contains(word);
	}

	/** Whether this is one of the familiar words that a game can pick. */
	public static boolean isAnswer(String word) {
		return ANSWER_SET.contains(word);
	}

	/** Whether this is one of the additional words that a game never picks. */
	public static boolean isGuessOnly(String word) {
		return isWord(word) && !isAnswer(word);
	}

	/** Return every word that's accepted as a guess, including the familiar ones. */
	public static Set<String> getAcceptedWords() {
		return Collections.unmodifiableSet(ACCEPTED);
	}

	/** Return every word that a game can ask the player to solve. */
	public static List<String> getAnswers() {
		return ANSWERS;
	}

	/** Read one word per line, ignoring blank lines and comments that start with "#". */
	private static List<String> read(String resource) {
		InputStream in = WordList.class.getResourceAsStream(resource);
		if (in == null)
			throw new IllegalStateException("missing resource: " + resource);
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			return reader.lines().map(String::trim).filter(s -> !s.isEmpty() && !s.startsWith("#"))
					.map(String::toUpperCase).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
