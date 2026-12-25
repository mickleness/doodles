package com.pump.rollover;

/**
 * How one letter of a guess compares to the target word. These are ordered from
 * least to most informative.
 */
public enum Mark {
	/** The letter isn't in the word (or all its occurrences are accounted for). */
	ABSENT,
	/** The letter is in the word, but in a different position. */
	PRESENT,
	/** The letter is in the right position. */
	CORRECT
}
