package com.pump.spareparts;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Chooses the puzzle for each day. Every level has its own puzzle each day, which is the next
 * line in the level's file. Changing the order of a file changes which days its puzzles are for.
 */
class DailyPuzzles {
	/** The day of the first puzzle in each file. */
	static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 1);

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG);

	private final Map<Level, List<SparePartsPuzzle>> puzzles = new EnumMap<>(Level.class);

	DailyPuzzles() {
		for (Level level : Level.values())
			puzzles.put(level, SparePartsPuzzle.readAll(level));
	}

	/** Return the puzzle for a day. After the last puzzle, this starts over with the first one. */
	SparePartsPuzzle get(Level level, LocalDate day) {
		List<SparePartsPuzzle> list = puzzles.get(level);
		return list.get((int) Math.floorMod(ChronoUnit.DAYS.between(FIRST_DAY, day), (long) list.size()));
	}

	/** Return true if a day has a puzzle that the player can play now. */
	static boolean isAvailable(LocalDate day, LocalDate today) {
		return !day.isBefore(FIRST_DAY) && !day.isAfter(today);
	}

	static String format(LocalDate day) {
		return FORMAT.format(day);
	}
}
