package com.pump.spareparts;

/** The hints a player can get. Each one can be used once in each puzzle. */
public enum Hint {
	STARTING_WORD("Reveal the Starting Word", "The one you take apart"),
	DOTS("Count the Letters", "How many each word needs"),
	CHECK_PUZZLE("Check My Work", "Marks what's right and wrong"),
	FIND_ROW("Match a Letter", "You pick it, we'll show its word"),
	PLACE_LETTER("Place a Letter", "You pick it, we'll put it in its spot");

	private final String title;
	private final String description;

	Hint(String title, String description) {
		this.title = title;
		this.description = description;
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	/** Whether this only makes sense once the player knows the starting word, because it's about one of its letters. */
	public boolean needsStartingWord() {
		return needsLetter();
	}

	/** Whether the player has to pick a letter for this hint. */
	public boolean needsLetter() {
		return this == FIND_ROW || this == PLACE_LETTER;
	}
}
