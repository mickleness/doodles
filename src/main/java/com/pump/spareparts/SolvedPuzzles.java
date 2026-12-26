package com.pump.spareparts;

import java.time.LocalDate;
import java.util.Locale;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Remembers which days' puzzles the player solved in each level, even after they quit. */
class SolvedPuzzles {
	private final Preferences prefs;

	SolvedPuzzles(Preferences prefs) {
		this.prefs = prefs;
	}

	boolean isSolved(Level level, LocalDate day) {
		return (prefs.getInt(getKey(level, day), 0) & getBit(day)) != 0;
	}

	void setSolved(Level level, LocalDate day) {
		String key = getKey(level, day);
		prefs.putInt(key, prefs.getInt(key, 0) | getBit(day));
		try {
			// save this now, in case the app doesn't quit normally
			prefs.flush();
		} catch (BackingStoreException e) {
			// the player can keep playing, and this might still be saved later
		}
	}

	/** Each level has one number for each month, such as "solved-easy-2026-12". */
	private static String getKey(Level level, LocalDate day) {
		return "solved-%s-%d-%02d".formatted(level.name().toLowerCase(Locale.ROOT), day.getYear(),
				day.getMonthValue());
	}

	/** Each day of the month is one bit of that number. */
	private static int getBit(LocalDate day) {
		return 1 << (day.getDayOfMonth() - 1);
	}
}
