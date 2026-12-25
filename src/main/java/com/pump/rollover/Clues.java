package com.pump.rollover;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What the guesses on the board prove about where letters can go.
 * <p>
 * This only uses the marks, not the word list, so it never reveals anything the
 * player couldn't work out from the board.
 */
class Clues {
	enum Placement {
		/** The word must have this letter here. */
		CERTAIN,
		/** The word can't have this letter here. */
		IMPOSSIBLE,
		/** The board doesn't settle it. */
		UNKNOWN
	}

	private static final int LENGTH = RolloverGame.WORD_LENGTH;
	private static final char NONE = 0;

	/** The letter in each column that is known to be correct, or NONE. */
	private final char[] known = new char[LENGTH];
	/** Whether a letter is known not to be in a column. */
	private final boolean[][] excluded = new boolean[LENGTH][128];
	/** The fewest and most times each letter can be in the word. */
	private final int[] min = new int[128];
	private final int[] max = new int[128];
	/** The letters that are known to be in the word. */
	private final List<Character> required = new ArrayList<>();

	/** @param word the word the guesses are scored against; this may be null if there are no guesses. */
	Clues(List<String> guesses, String word) {
		Arrays.fill(max, LENGTH);
		for (String guess : guesses)
			addGuess(guess, RolloverGame.score(guess, word));
		for (char letter = 0; letter < min.length; letter++) {
			if (min[letter] > 0)
				required.add(letter);
		}
	}

	private void addGuess(String guess, Mark[] marks) {
		int[] found = new int[128];
		for (int column = 0; column < LENGTH; column++) {
			char letter = guess.charAt(column);
			if (marks[column] != Mark.ABSENT)
				found[letter]++;
			if (marks[column] == Mark.CORRECT)
				known[column] = letter;
			else
				excluded[column][letter] = true;
		}
		for (int column = 0; column < LENGTH; column++) {
			char letter = guess.charAt(column);
			min[letter] = Math.max(min[letter], found[letter]);
			// a guess that has a letter too many times shows exactly how many there are
			if (marks[column] == Mark.ABSENT)
				max[letter] = Math.min(max[letter], found[letter]);
		}
	}

	/** Return how many times a letter is known to be in the word. */
	int getKnownCount(char letter) {
		return min[letter];
	}

	Placement getPlacement(char letter, int column) {
		if (!canFill(0, new int[128], letter, column, true))
			return Placement.IMPOSSIBLE;
		if (!canFill(0, new int[128], letter, column, false))
			return Placement.CERTAIN;
		return Placement.UNKNOWN;
	}

	/** Whether some way to finish a word would fit every clue. A finished word has to fit them itself. */
	boolean canStartWith(String start) {
		int[] used = new int[128];
		for (int column = 0; column < start.length(); column++) {
			char letter = start.charAt(column);
			if (known[column] != NONE && known[column] != letter)
				return false;
			if (excluded[column][letter] || used[letter] >= max[letter])
				return false;
			used[letter]++;
		}
		return canFill(start.length(), used, NONE, -1, true);
	}

	/**
	 * Whether the columns from a starting point can be filled without contradicting
	 * a clue.
	 *
	 * @param used       how many times each letter is used before that column.
	 * @param testLetter the letter being tested.
	 * @param testColumn the column it's being tested in.
	 * @param present    whether that column must or must not have that letter.
	 */
	private boolean canFill(int column, int[] used, char testLetter, int testColumn, boolean present) {
		if (column == LENGTH)
			return required.stream().allMatch(letter -> used[letter] >= min[letter]);
		if (column == testColumn && present)
			return canUse(testLetter, column, used, testLetter, testColumn, present);
		for (char letter : required) {
			if (!(column == testColumn && letter == testLetter)
					&& canUse(letter, column, used, testLetter, testColumn, present))
				return true;
		}
		// some other letter that there aren't any clues about
		return known[column] == NONE && canFill(column + 1, used, testLetter, testColumn, present);
	}

	private boolean canUse(char letter, int column, int[] used, char testLetter, int testColumn, boolean present) {
		if (known[column] != NONE && known[column] != letter)
			return false;
		if (excluded[column][letter] || used[letter] >= max[letter])
			return false;
		used[letter]++;
		boolean result = canFill(column + 1, used, testLetter, testColumn, present);
		used[letter]--;
		return result;
	}
}
