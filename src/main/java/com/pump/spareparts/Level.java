package com.pump.spareparts;

import java.awt.Color;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.pump.rollover.Theme;

/** How hard the game is. Each level has its own puzzles, and gives away some hints from the start. */
public enum Level {
	EASY("Easy", "Shows the starting word and the dots", "puzzles.txt", Theme.getRoundColor(1),
			EnumSet.of(Hint.STARTING_WORD, Hint.DOTS)),
	MEDIUM("Medium", "Shows the starting word", "puzzles-2.txt", Theme.getRoundColor(3),
			EnumSet.of(Hint.STARTING_WORD)),
	CHALLENGE("Challenge", "All four words are mixed together", "puzzles-3.txt", Theme.getRoundColor(4),
			EnumSet.noneOf(Hint.class));

	private final String title;
	private final String description;
	private final String fileName;
	private final Color color;
	private final Set<Hint> givenHints;

	Level(String title, String description, String fileName, Color color, Set<Hint> givenHints) {
		this.title = title;
		this.description = description;
		this.fileName = fileName;
		this.color = color;
		this.givenHints = Collections.unmodifiableSet(givenHints);
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	/** Return the color of this level's button, and of its dot on the calendar. */
	Color getColor() {
		return color;
	}

	/** Return the resource that has this level's puzzles. */
	String getFileName() {
		return fileName;
	}

	/** Return what every puzzle shows from the start. The player doesn't need these hints. */
	public Set<Hint> getGivenHints() {
		return givenHints;
	}
}
