package com.pump.spareparts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * The (UI-independent) state of one puzzle: where the player has put each letter of the
 * source word, and what hints have told them. Letters are identified by
 * their index in the source word, because a word can have the same letter twice.
 * <p>
 * Unless the level shows it, the player isn't told which of the four words is the source.
 * They can take apart any of them, but only one at a time: that's the source until all of its letters
 * are back.
 */
public class SparePartsGame {
	/** A place on one of the four words. */
	public record Cell(int row, int column) {
	}

	/** What happens if a letter is put on a cell. */
	public enum Move {
		ALLOWED,
		/** The cell already has that letter, so nothing would change. */
		SAME_LETTER,
		/** The word already has as many new letters as any word can. */
		ROW_FULL,
		/** The word, or the letter that's already on the cell, is known to be right. */
		LOCKED,
		/** The letter is from another word than the one that's being taken apart. */
		OTHER_SOURCE
	}

	private static final int LETTER_COUNT = SparePartsPuzzle.WORD_LENGTH;

	private final SparePartsPuzzle puzzle;
	private final Level level;
	/** All four words, shuffled so their order doesn't show which one is the source. */
	private final List<String> words = new ArrayList<>();
	/** What each of those words turns into. The replaced letters are upper case. The source stays the same. */
	private final List<String> answers = new ArrayList<>();
	/** Where each letter of the source word is, or null if it isn't on a word. */
	private final Cell[] cells = new Cell[LETTER_COUNT];
	/** Where each letter goes. */
	private final Cell[] solution = new Cell[LETTER_COUNT];

	/** The hints the player asked for. This doesn't include what the level showed them. */
	private final Set<Hint> usedHints = EnumSet.noneOf(Hint.class);
	/** The word that has to be taken apart to solve this puzzle. */
	private final int startingRow;
	/** Whether the player knows which word that is. */
	private boolean startingRowKnown;
	/** The word that's being taken apart, or -1 if the player hasn't started. It might not be the right one. */
	private int sourceRow = -1;
	private boolean dotsShown;
	private boolean solutionShown;
	/** The words that are known to be right, so they can't be changed. */
	private final boolean[] rowLocked;
	/** The words that are known to be wrong. */
	private final boolean[] rowWrong;
	/** The letters that are known to be in the right place, so they can't be moved. */
	private final boolean[] letterRight = new boolean[LETTER_COUNT];
	/** The letters whose word is known. */
	private final boolean[] rowFound = new boolean[LETTER_COUNT];

	public SparePartsGame(SparePartsPuzzle puzzle, Level level, Random random) {
		this.puzzle = puzzle;
		this.level = level;
		List<Integer> order = new ArrayList<>(IntStream.rangeClosed(0, puzzle.words().size()).boxed().toList());
		Collections.shuffle(order, random);
		for (int i : order) {
			// the last one is the source
			boolean source = i == puzzle.words().size();
			words.add(source ? puzzle.source() : puzzle.words().get(i));
			answers.add(source ? puzzle.source() : puzzle.answers().get(i));
		}
		startingRow = order.indexOf(puzzle.words().size());
		rowLocked = new boolean[words.size()];
		rowWrong = new boolean[words.size()];
		for (int row = 0; row < words.size(); row++) {
			for (int column = 0; column < SparePartsPuzzle.WORD_LENGTH; column++) {
				Cell cell = new Cell(row, column);
				if (Character.isUpperCase(answers.get(row).charAt(column)))
					solution[findUnassignedLetter(cell)] = cell;
			}
		}
		if (level.getGivenHints().contains(Hint.STARTING_WORD))
			showStartingWord();
		dotsShown = level.getGivenHints().contains(Hint.DOTS);
	}

	private int findUnassignedLetter(Cell cell) {
		return IntStream.range(0, LETTER_COUNT).filter(i -> solution[i] == null && matchesSolution(i, cell)).findFirst()
				.orElseThrow();
	}

	public SparePartsPuzzle getPuzzle() {
		return puzzle;
	}

	public Level getLevel() {
		return level;
	}

	public int getRowCount() {
		return words.size();
	}

	/** Return a word without any letters on top of it. */
	public String getWord(int row) {
		return words.get(row);
	}

	/** Whether to show which word is the source. */
	public boolean isStartingWordShown() {
		return startingRowKnown || isFinished();
	}

	/** Return the word that's being taken apart, or -1 if the player hasn't picked one. */
	public int getSourceRow() {
		return sourceRow;
	}

	/** Start taking a word apart. This only works if the player hasn't picked another one. */
	public boolean chooseSource(int row) {
		if (sourceRow == -1)
			sourceRow = row;
		return sourceRow == row;
	}

	/** Forget which word is being taken apart if none of its letters are used, so the player can pick another one. */
	public void releaseSource() {
		if (!startingRowKnown && Arrays.stream(cells).allMatch(Objects::isNull) && sourceRow != -1) {
			rowWrong[sourceRow] = false;
			sourceRow = -1;
		}
	}

	private String getSource() {
		return words.get(sourceRow);
	}

	/** Return the words that letters go on. */
	private IntStream targetRows() {
		return IntStream.range(0, getRowCount()).filter(row -> row != sourceRow);
	}

	/** Return where a letter is, or null if it isn't on a word. */
	public Cell getCell(int letter) {
		return cells[letter];
	}

	/** Return the letter that's on top of a cell, or -1. */
	public int getLetter(Cell cell) {
		return Arrays.asList(cells).indexOf(cell);
	}

	/** Return how many letters have been put on a word. */
	public int getPlacedCount(int row) {
		return (int) Arrays.stream(cells).filter(cell -> cell != null && cell.row() == row).count();
	}

	/** Whether the player can move a letter. */
	public boolean isMovable(int letter) {
		return !isFinished() && !letterRight[letter] && (cells[letter] == null || !rowLocked[cells[letter].row()]);
	}

	/** Return whether a letter can be moved to a cell. If that has another letter on top, it's replaced. */
	public Move checkMove(int letter, Cell cell) {
		if (sourceRow == -1 || cell.row() == sourceRow)
			return Move.OTHER_SOURCE;
		int covered = getLetter(cell);
		if (!isMovable(letter) || rowLocked[cell.row()] || (covered != -1 && !isMovable(covered)))
			return Move.LOCKED;
		if (getSource().charAt(letter) == words.get(cell.row()).charAt(cell.column()))
			return Move.SAME_LETTER;
		boolean staysInRow = cells[letter] != null && cells[letter].row() == cell.row();
		if (!staysInRow && covered == -1 && getPlacedCount(cell.row()) == SparePartsPuzzle.MAX_REPLACEMENTS)
			return Move.ROW_FULL;
		return Move.ALLOWED;
	}

	/** Put a letter on a cell, if that's allowed. */
	public Move place(int letter, Cell cell) {
		Move move = checkMove(letter, cell);
		if (move == Move.ALLOWED)
			moveLetter(letter, cell);
		return move;
	}

	/** Take a letter off of a word. */
	public void remove(int letter) {
		if (isMovable(letter))
			moveLetter(letter, null);
	}

	/** Take every letter off of the words, except for the ones that are known to be right. */
	public void clear() {
		for (int letter = 0; letter < LETTER_COUNT; letter++)
			remove(letter);
		releaseSource();
	}

	/** Whether {@link #clear()} would do anything. */
	public boolean canClear() {
		return letters().anyMatch(letter -> cells[letter] != null && isMovable(letter));
	}

	/** Move a letter, and forget what was known about the words that changes. */
	private void moveLetter(int letter, Cell cell) {
		Cell old = cells[letter];
		if (cell == null ? old == null : cell.equals(old))
			return;
		if (cell != null) {
			int covered = getLetter(cell);
			if (covered != -1)
				moveLetter(covered, null);
			rowWrong[cell.row()] = false;
		}
		if (old != null)
			rowWrong[old.row()] = false;
		cells[letter] = cell;
	}

	/** Return what a word currently looks like, in lower case. */
	public String getText(int row) {
		StringBuilder text = new StringBuilder(words.get(row));
		for (int letter = 0; letter < cells.length; letter++) {
			if (cells[letter] != null && cells[letter].row() == row)
				text.setCharAt(cells[letter].column(), getSource().charAt(letter));
		}
		return text.toString();
	}

	/** Whether a word has been changed into another real word. It might still need another letter. */
	public boolean isNewWord(int row) {
		return getPlacedCount(row) > 0 && SparePartsPuzzle.isWord(getText(row));
	}

	/**
	 * Whether to highlight a word because it's a real word. It might not be the right one,
	 * but if the player already knows it's wrong then it isn't highlighted. If the dots are
	 * showing, that includes a word with too few or too many new letters.
	 */
	public boolean isHighlighted(int row) {
		if (rowLocked[row] || isFinished())
			return true;
		boolean wrongCount = dotsShown && getPlacedCount(row) != getRequiredCount(row);
		return isNewWord(row) && !rowWrong[row] && !wrongCount;
	}

	/** Whether every letter is on a word. */
	public boolean isEveryLetterPlaced() {
		return !Arrays.asList(cells).contains(null);
	}

	/** Whether every letter is used and every word is real. Any solution counts. */
	public boolean isSolved() {
		return isEveryLetterPlaced() && targetRows().allMatch(this::isNewWord);
	}

	/** Whether the player solved the puzzle or gave up. */
	public boolean isFinished() {
		return solutionShown || isSolved();
	}

	/** Give up: put every letter where it goes. */
	public void showSolution() {
		if (isFinished())
			return;
		showStartingWord();
		System.arraycopy(solution, 0, cells, 0, cells.length);
		Arrays.fill(rowWrong, false);
		Arrays.fill(letterRight, false);
		solutionShown = true;
	}

	/** Whether the player gave up. */
	public boolean isSolutionShown() {
		return solutionShown;
	}

	// ---- hints ----

	private static IntStream letters() {
		return IntStream.range(0, LETTER_COUNT);
	}

	/** Whether the player already used a hint in this puzzle. */
	public boolean isUsed(Hint hint) {
		return usedHints.contains(hint);
	}

	/** Whether the player used any hint in this puzzle. */
	public boolean isAnyHintUsed() {
		return !usedHints.isEmpty();
	}

	/** Whether the player hasn't used a hint yet, and it might tell them something new. */
	public boolean isAvailable(Hint hint) {
		if (isFinished() || isUsed(hint) || (hint.needsStartingWord() && !startingRowKnown))
			return false;
		return switch (hint) {
			case STARTING_WORD -> !startingRowKnown;
			case DOTS -> !dotsShown && !isRequiredCountKnown();
			case CHECK_PUZZLE -> sourceRow != -1 && !rowWrong[sourceRow] && targetRows().anyMatch(this::isWorthChecking);
			case FIND_ROW, PLACE_LETTER -> letters().anyMatch(letter -> isAvailable(hint, letter));
		};
	}

	/** Whether checking a word would tell the player something they don't already know. */
	private boolean isWorthChecking(int row) {
		if (getPlacedCount(row) == 0 || rowLocked[row] || rowWrong[row])
			return false;
		// if every letter is known to be right, the only question is whether there should be another one
		boolean unsure = letters().anyMatch(i -> cells[i] != null && cells[i].row() == row && !letterRight[i]);
		return unsure || !startingRowKnown || !(dotsShown || isRequiredCountKnown());
	}

	/** Whether the player can use a hint on a letter. */
	public boolean isAvailable(Hint hint, int letter) {
		if (isUsed(hint) || !startingRowKnown || !isMovable(letter))
			return false;
		return hint == Hint.PLACE_LETTER || (hint == Hint.FIND_ROW && !rowFound[letter]);
	}

	/** Use a hint that isn't about a letter. */
	public void use(Hint hint) {
		if (hint.needsLetter() || !isAvailable(hint))
			throw new IllegalStateException(hint.toString());
		usedHints.add(hint);
		switch (hint) {
			case STARTING_WORD -> showStartingWord();
			case DOTS -> {
				// the word without any dots has to be the starting word, so show that too
				showStartingWord();
				dotsShown = true;
			}
			default -> checkPuzzle();
		}
	}

	/** Use a hint on a letter. {@link Hint#FIND_ROW} takes the letter off of a word, unless that's the right word. */
	public void use(Hint hint, int letter) {
		if (!hint.needsLetter() || !isAvailable(hint, letter))
			throw new IllegalStateException(hint + " " + letter);
		usedHints.add(hint);
		matchSolutionToLetters();
		Cell target = solution[letter];
		if (hint == Hint.FIND_ROW) {
			rowFound[letter] = true;
			if (cells[letter] != null && cells[letter].row() != target.row())
				moveLetter(letter, null);
			return;
		}
		// a full word always has a wrong letter, because this one isn't on it yet
		boolean staysInRow = cells[letter] != null && cells[letter].row() == target.row();
		if (!staysInRow && getLetter(target) == -1
				&& getPlacedCount(target.row()) == SparePartsPuzzle.MAX_REPLACEMENTS)
			moveLetter(letters().filter(i -> cells[i] != null && cells[i].row() == target.row() && !isRight(i))
					.findFirst().orElseThrow(), null);
		moveLetter(letter, target);
		letterRight[letter] = true;
	}

	/** If the player was taking apart another word, its letters go back. */
	private void showStartingWord() {
		if (sourceRow != startingRow) {
			clear();
			sourceRow = startingRow;
		}
		startingRowKnown = true;
	}

	/** The words can't be right if the letters are from the wrong word, so only show that. */
	private void checkPuzzle() {
		if (sourceRow != startingRow) {
			rowWrong[sourceRow] = true;
			return;
		}
		startingRowKnown = true;
		for (int row : targetRows().toArray()) {
			if (getPlacedCount(row) == 0 || rowLocked[row])
				continue;
			boolean right = getText(row).equalsIgnoreCase(answers.get(row));
			rowLocked[row] = right;
			rowWrong[row] = !right;
		}
		letters().filter(this::isRight).forEach(letter -> letterRight[letter] = true);
	}

	private boolean isRight(int letter) {
		return cells[letter] != null && matchesSolution(letter, cells[letter]);
	}

	private boolean matchesSolution(int letter, Cell cell) {
		return answers.get(cell.row()).charAt(cell.column()) == Character.toUpperCase(puzzle.source().charAt(letter));
	}

	/**
	 * If the source word has a letter twice, the player might have put one of them where
	 * the other one was going to go. That's just as right, so trade them.
	 */
	private void matchSolutionToLetters() {
		for (int letter = 0; letter < LETTER_COUNT; letter++) {
			if (isRight(letter)) {
				int other = Arrays.asList(solution).indexOf(cells[letter]);
				solution[other] = solution[letter];
				solution[letter] = cells[letter];
			}
		}
		// the same goes for a letter that's on the right word, but in the wrong place. One trade
		// can make another one worthwhile if the source word has a letter three times.
		while (tradeRepeatedLetters()) {
		}
	}

	/** Trade where two identical letters go, if that means more letters are on the right word. Return false if there's nothing to trade. */
	private boolean tradeRepeatedLetters() {
		for (int i = 0; i < LETTER_COUNT; i++) {
			for (int j = i + 1; j < LETTER_COUNT; j++) {
				if (puzzle.source().charAt(i) != puzzle.source().charAt(j) || rowFound[i] || rowFound[j])
					continue;
				Cell first = solution[i];
				Cell second = solution[j];
				if (countOnRow(i, second) + countOnRow(j, first) > countOnRow(i, first) + countOnRow(j, second)) {
					solution[i] = second;
					solution[j] = first;
					return true;
				}
			}
		}
		return false;
	}

	/** Return 1 if a letter is on the same word as a cell, or 0. */
	private int countOnRow(int letter, Cell cell) {
		return cells[letter] != null && cells[letter].row() == cell.row() ? 1 : 0;
	}

	/** Whether to show how many letters go on each word. */
	public boolean isDotsShown() {
		return dotsShown;
	}

	/** Return how many letters go on a word. */
	public int getRequiredCount(int row) {
		return (int) answers.get(row).chars().filter(Character::isUpperCase).count();
	}

	/** Whether other hints already showed how many letters go on each word. */
	private boolean isRequiredCountKnown() {
		int pairs = 0;
		for (int row : targetRows().toArray()) {
			int r = row;
			long known = rowLocked[row] ? getRequiredCount(row)
					: letters().filter(i -> letterRight[i] ? cells[i].row() == r : rowFound[i] && solution[i].row() == r)
							.count();
			if (rowLocked[row] && known == 1)
				return true;
			if (known == SparePartsPuzzle.MAX_REPLACEMENTS)
				pairs++;
		}
		return pairs == 2;
	}

	/** Whether a word is known to be right, and can't be changed. */
	public boolean isRowLocked(int row) {
		return rowLocked[row];
	}

	/** Whether a word is known to be wrong. For the source, that means it's the wrong word to take apart. */
	public boolean isRowWrong(int row) {
		return rowWrong[row];
	}

	/** Whether a letter is known to be in the right place. */
	public boolean isLetterRight(int letter) {
		return letterRight[letter];
	}

	/**
	 * Return the word that a letter is known to go on, or -1. If the source word repeats that
	 * letter, and the word already has as many of them as it needs, then this one isn't needed.
	 */
	public int getFoundRow(int letter) {
		if (!rowFound[letter])
			return -1;
		int row = solution[letter].row();
		int[] same = letters().filter(i -> puzzle.source().charAt(i) == puzzle.source().charAt(letter)).toArray();
		long needed = Arrays.stream(same).filter(i -> solution[i].row() == row).count();
		long others = Arrays.stream(same).filter(i -> i != letter && cells[i] != null && cells[i].row() == row).count();
		return others >= needed ? -1 : row;
	}
}
