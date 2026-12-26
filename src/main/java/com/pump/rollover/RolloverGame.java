package com.pump.rollover;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.pump.words.WordList;

/**
 * The (UI-independent) state of a game of Rollover.
 * <p>
 * The player has to solve five random words, one per round, on a board that holds five
 * guesses. Each time a word is solved the board "rolls over": the oldest guess (the top
 * row) and the newest guess (the solved word) are discarded, and every remaining guess is
 * scored against the next word as a free clue. The game is lost when the last row
 * is filled without solving a word. There is no limit on the total number of guesses,
 * because solving a word makes room for more.
 * <p>
 * The game never picks an obscure word, but when the board is nearly full and only one
 * familiar word is possible, the player may solve the round with an obscure word that
 * fits every clue.
 */
public class RolloverGame {
	public static final int WORD_LENGTH = 5;
	/** How many words the player has to solve to win. */
	public static final int WORD_COUNT = 5;
	public static final int MAX_ROWS = 5;

	/** With this many empty rows or fewer, an obscure word may be accepted. */
	private static final int LENIENT_ROWS = 2;

	public enum Status {
		/** Waiting for a guess. */
		PLAYING,
		/** The current word was just solved: call {@link RolloverGame#rollOver()}. */
		SOLVED,
		/** All the words are solved. */
		WON,
		/** The board filled up. */
		LOST
	}

	private final Random random;
	private final List<String> guesses = new ArrayList<>();
	private final List<String> solvedWords = new ArrayList<>();
	/** Every guess in this game, including those that are no longer on the board. */
	private final Set<String> guessedWords = new HashSet<>();
	/** The words that were replaced by an obscure word, which the player was told about. */
	private final Set<String> replacedWords = new HashSet<>();
	private String word;
	/** The word that the last guess was accepted instead of, or null. */
	private String replacedWord;
	private int round;
	private int guessCount;
	private Status status = Status.PLAYING;

	public RolloverGame(Random random) {
		this.random = random;
		pickWord();
	}

	public Status getStatus() {
		return status;
	}

	/** The guesses currently on the board, from top to bottom. */
	public List<String> getGuesses() {
		return Collections.unmodifiableList(guesses);
	}

	/** The word to solve. */
	public String getWord() {
		return word;
	}

	/**
	 * If the last guess solved the round even though it wasn't the word the game had
	 * picked, return the word the game had picked. Otherwise return null.
	 */
	public String getReplacedWord() {
		return replacedWord;
	}

	/** The number of words that were solved before the current one. */
	public int getRound() {
		return round;
	}

	/** The words solved so far, in order, including the current one if it was just solved. */
	public List<String> getSolvedWords() {
		return Collections.unmodifiableList(solvedWords);
	}

	/** The number of words solved so far, including the current one if it was just solved. */
	public int getSolvedCount() {
		return solvedWords.size();
	}

	/** The number of guesses so far, including those that are no longer on the board. */
	public int getGuessCount() {
		return guessCount;
	}

	public int getEmptyRowCount() {
		return MAX_ROWS - guesses.size();
	}

	/**
	 * Add a guess to the board. The caller is responsible for checking that it's
	 * in the {@link WordList}, and that it wasn't already guessed.
	 */
	public Status guess(String guess) {
		if (status != Status.PLAYING)
			throw new IllegalStateException("status: " + status);
		if (guess.length() != WORD_LENGTH)
			throw new IllegalArgumentException(guess);
		replacedWord = null;
		if (canReplaceWord(guess)) {
			replacedWord = word;
			word = guess;
		}
		guesses.add(guess);
		guessedWords.add(guess);
		guessCount++;
		if (guess.equals(word)) {
			solvedWords.add(word);
			status = round == WORD_COUNT - 1 ? Status.WON : Status.SOLVED;
		} else if (getEmptyRowCount() == 0)
			status = Status.LOST;
		return status;
	}

	/**
	 * Whether to accept an obscure word as the answer. If several candidates are left
	 * then the player still has to narrow them down, so an obscure word isn't a shortcut.
	 */
	private boolean canReplaceWord(String guess) {
		return getEmptyRowCount() <= LENIENT_ROWS && WordList.isGuessOnly(guess) && fitsClues(guess)
				&& getPossibleWords().size() == 1;
	}

	/**
	 * Discard the first and last guesses, recolor the others and move on to the next
	 * round.
	 */
	public void rollOver() {
		if (status != Status.SOLVED)
			throw new IllegalStateException("status: " + status);
		if (replacedWord != null)
			replacedWords.add(replacedWord);
		guesses.removeLast();
		// the first guess on an empty board might be right, and then there isn't another one
		if (!guesses.isEmpty())
			guesses.removeFirst();
		round++;
		status = Status.PLAYING;
		pickWord();
	}

	/** Pick a random word that the player can still guess. */
	private void pickWord() {
		List<String> words = new ArrayList<>(WordList.getAnswers());
		words.removeIf(this::isUsed);
		word = words.get(random.nextInt(words.size()));
	}

	/** Whether the player already guessed a word in this game, so they can't guess it again. */
	public boolean isGuessed(String word) {
		return guessedWords.contains(word);
	}

	/** Whether the player already guessed or was told a word in this game, so it can't be the answer. */
	boolean isUsed(String word) {
		return isGuessed(word) || replacedWords.contains(word);
	}

	/** Return the colors of each guess on the board. */
	public List<Mark[]> getMarks() {
		List<Mark[]> list = new ArrayList<>();
		for (String guess : guesses)
			list.add(score(guess, word));
		return list;
	}

	/** Whether a word fits every guess on the board. */
	public boolean fitsClues(String word) {
		List<Mark[]> marks = getMarks();
		for (int row = 0; row < marks.size(); row++) {
			if (!Arrays.equals(marks.get(row), score(guesses.get(row), word)))
				return false;
		}
		return true;
	}

	/**
	 * Return every word that could be the current answer, judging by the guesses on
	 * the board. A game doesn't ask for the same word twice.
	 */
	public List<String> getPossibleWords() {
		return WordList.getAnswers().stream().filter(word -> fitsClues(word) && !isUsed(word)).toList();
	}

	/**
	 * Return the best mark for each letter used on the board, relative to the
	 * current word.
	 */
	public Map<Character, Mark> getLetterMarks() {
		Map<Character, Mark> map = new HashMap<>();
		List<Mark[]> marks = getMarks();
		for (int row = 0; row < marks.size(); row++) {
			for (int i = 0; i < WORD_LENGTH; i++)
				map.merge(guesses.get(row).charAt(i), marks.get(row)[i], (a, b) -> a.compareTo(b) >= 0 ? a : b);
		}
		return map;
	}

	/**
	 * Compare a guess to a word. If a guess repeats a letter more often than the
	 * word does, then the extra letters are {@link Mark#ABSENT}.
	 */
	static Mark[] score(String guess, String word) {
		Mark[] marks = new Mark[WORD_LENGTH];
		Arrays.fill(marks, Mark.ABSENT);
		int[] unmatched = new int[128];
		for (int i = 0; i < WORD_LENGTH; i++) {
			if (guess.charAt(i) == word.charAt(i))
				marks[i] = Mark.CORRECT;
			else
				unmatched[word.charAt(i)]++;
		}
		for (int i = 0; i < WORD_LENGTH; i++) {
			if (marks[i] != Mark.CORRECT && unmatched[guess.charAt(i)]-- > 0)
				marks[i] = Mark.PRESENT;
		}
		return marks;
	}
}
