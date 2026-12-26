'use strict';

// The rules of Spare Parts, without any UI. This is a port of SparePartsGame.java and the
// classes it uses, so change both together.

const WORD_LENGTH = 5;
const MAX_REPLACEMENTS = 2;

const Hint = {
	STARTING_WORD: { title: 'Reveal the Starting Word', description: 'The one you take apart' },
	DOTS: { title: 'Count the Letters', description: 'How many each word needs' },
	CHECK_PUZZLE: { title: 'Check My Work', description: "Marks what's right and wrong" },
	/** The player has to pick a letter for the next two, so they need to know the starting word. */
	FIND_ROW: { title: 'Match a Letter', description: "You pick it, we'll show its word", needsLetter: true },
	PLACE_LETTER: { title: 'Place a Letter', description: "You pick it, we'll put it in its spot", needsLetter: true },
};

/** How hard the game is. Each level has its own puzzles, and gives away some hints from the start. */
const Level = {
	EASY: { key: 'easy', title: 'Easy', description: 'Shows the starting word and the dots',
		givenHints: [Hint.STARTING_WORD, Hint.DOTS] },
	MEDIUM: { key: 'medium', title: 'Medium', description: 'Shows the starting word',
		givenHints: [Hint.STARTING_WORD] },
	CHALLENGE: { key: 'challenge', title: 'Challenge', description: 'All four words are mixed together',
		givenHints: [] },
};

/** What happens if a letter is put on a cell. */
const Move = {
	ALLOWED: 'allowed',
	/** The cell already has that letter, so nothing would change. */
	SAME_LETTER: 'same letter',
	/** The word already has as many new letters as any word can. */
	ROW_FULL: 'row full',
	/** The word, or the letter that's already on the cell, is known to be right. */
	LOCKED: 'locked',
	/** The letter is from another word than the one that's being taken apart. */
	OTHER_SOURCE: 'other source',
};

const ACCEPTED_WORDS = new Set([...ANSWERS, ...GUESSES]);

/** Read a line like "civic,trick fatal stout,Crick VItal stoIC". */
function parsePuzzle(line) {
	const [source, words, answers] = line.split(',');
	return { source, words: words.split(' '), answers: answers.split(' ') };
}

/** Return the numbers from 0 to 3 in a random order. */
function shuffleRows() {
	const order = [0, 1, 2, 3];
	for (let i = order.length - 1; i > 0; i--) {
		const j = Math.floor(Math.random() * (i + 1));
		[order[i], order[j]] = [order[j], order[i]];
	}
	return order;
}

/** A place on one of the four words is a number: its row and column. NOWHERE is a letter that isn't on a word. */
const NOWHERE = -1;
const toCell = (row, column) => row * WORD_LENGTH + column;
const getRow = cell => cell === NOWHERE ? -1 : Math.floor(cell / WORD_LENGTH);
const getColumn = cell => cell % WORD_LENGTH;

const LETTERS = [0, 1, 2, 3, 4];
const isUpperCase = c => c >= 'A' && c <= 'Z';

/**
 * The state of one puzzle: where the player has put each letter of the source word, and
 * what hints have told them. Letters are identified by their index in the source word,
 * because a word can have the same letter twice.
 *
 * Unless the level shows it, the player isn't told which of the four words is the source.
 * They can take apart any of them, but only one at a time: that's the source until all of
 * its letters are back.
 */
class SparePartsGame {
	/** @param order the order of the four words, where 3 is the source. */
	constructor(puzzle, level, order = shuffleRows()) {
		this.puzzle = puzzle;
		this.level = level;
		this.words = order.map(i => i === 3 ? puzzle.source : puzzle.words[i]);
		/** What each word turns into. The replaced letters are upper case. The source stays the same. */
		this.answers = order.map(i => i === 3 ? puzzle.source : puzzle.answers[i]);
		this.startingRow = order.indexOf(3);
		/** Whether the player knows which word to take apart. */
		this.startingRowKnown = false;
		/** The word that's being taken apart, or -1. It might not be the right one. */
		this.sourceRow = -1;
		/** Where each letter of the source word is. */
		this.cells = LETTERS.map(() => NOWHERE);
		/** The hints the player asked for. This doesn't include what the level showed them. */
		this.usedHints = new Set();
		this.solutionShown = false;
		/** The words that are known to be right, so they can't be changed, or wrong. */
		this.rowLocked = this.words.map(() => false);
		this.rowWrong = this.words.map(() => false);
		/** The letters that are known to be in the right place, so they can't be moved. */
		this.letterRight = LETTERS.map(() => false);
		/** The letters whose word is known. */
		this.rowFound = LETTERS.map(() => false);
		/** Where each letter goes. */
		this.solution = LETTERS.map(() => NOWHERE);
		this.answers.forEach((answer, row) => {
			for (let column = 0; column < WORD_LENGTH; column++) {
				const cell = toCell(row, column);
				if (isUpperCase(answer[column]))
					this.solution[LETTERS.find(i => this.solution[i] === NOWHERE && this.matchesSolution(i, cell))] = cell;
			}
		});
		if (level.givenHints.includes(Hint.STARTING_WORD))
			this.showStartingWord();
		this.dotsShown = level.givenHints.includes(Hint.DOTS);
	}

	/** Whether to show which word is the source. */
	isStartingWordShown() {
		return this.startingRowKnown || this.isFinished();
	}

	/** Start taking a word apart. This only works if the player hasn't picked another one. */
	chooseSource(row) {
		if (this.sourceRow === -1)
			this.sourceRow = row;
		return this.sourceRow === row;
	}

	/** Forget which word is being taken apart if none of its letters are used, so the player can pick another one. */
	releaseSource() {
		if (!this.startingRowKnown && this.sourceRow !== -1 && this.cells.every(cell => cell === NOWHERE)) {
			this.rowWrong[this.sourceRow] = false;
			this.sourceRow = -1;
		}
	}

	/** Return the words that letters go on. */
	getTargetRows() {
		return [0, 1, 2, 3].filter(row => row !== this.sourceRow);
	}

	/** Return the letter that's on top of a cell, or -1. */
	getLetter(cell) {
		return this.cells.indexOf(cell);
	}

	isOnRow(letter, row) {
		return this.cells[letter] !== NOWHERE && getRow(this.cells[letter]) === row;
	}

	/** Return how many letters have been put on a word. */
	getPlacedCount(row) {
		return LETTERS.filter(letter => this.isOnRow(letter, row)).length;
	}

	/** Whether the player can move a letter. */
	isMovable(letter) {
		return !this.isFinished() && !this.letterRight[letter]
			&& (this.cells[letter] === NOWHERE || !this.rowLocked[getRow(this.cells[letter])]);
	}

	/** Return whether a letter can be moved to a cell. If that has another letter on top, it's replaced. */
	checkMove(letter, cell) {
		const row = getRow(cell);
		if (this.sourceRow === -1 || row === this.sourceRow)
			return Move.OTHER_SOURCE;
		const covered = this.getLetter(cell);
		if (!this.isMovable(letter) || this.rowLocked[row] || (covered !== -1 && !this.isMovable(covered)))
			return Move.LOCKED;
		if (this.words[this.sourceRow][letter] === this.words[row][getColumn(cell)])
			return Move.SAME_LETTER;
		if (!this.isOnRow(letter, row) && covered === -1 && this.getPlacedCount(row) === MAX_REPLACEMENTS)
			return Move.ROW_FULL;
		return Move.ALLOWED;
	}

	/** Put a letter on a cell, if that's allowed. */
	place(letter, cell) {
		const move = this.checkMove(letter, cell);
		if (move === Move.ALLOWED)
			this.moveLetter(letter, cell);
		return move;
	}

	/** Take a letter off of a word. */
	remove(letter) {
		if (this.isMovable(letter))
			this.moveLetter(letter, NOWHERE);
	}

	/** Take every letter off of the words, except for the ones that are known to be right. */
	clear() {
		LETTERS.forEach(letter => this.remove(letter));
		this.releaseSource();
	}

	/** Whether clear() would do anything. */
	canClear() {
		return LETTERS.some(letter => this.cells[letter] !== NOWHERE && this.isMovable(letter));
	}

	/** Move a letter, and forget what was known about the words that changes. */
	moveLetter(letter, cell) {
		const old = this.cells[letter];
		if (cell === old)
			return;
		if (cell !== NOWHERE) {
			const covered = this.getLetter(cell);
			if (covered !== -1)
				this.moveLetter(covered, NOWHERE);
			this.rowWrong[getRow(cell)] = false;
		}
		if (old !== NOWHERE)
			this.rowWrong[getRow(old)] = false;
		this.cells[letter] = cell;
	}

	/** Return what a word currently looks like, in lower case. */
	getText(row) {
		const text = [...this.words[row]];
		for (const letter of LETTERS) {
			if (this.isOnRow(letter, row))
				text[getColumn(this.cells[letter])] = this.words[this.sourceRow][letter];
		}
		return text.join('');
	}

	/** Whether a word has been changed into another real word. It might still need another letter. */
	isNewWord(row) {
		return this.getPlacedCount(row) > 0 && ACCEPTED_WORDS.has(this.getText(row).toUpperCase());
	}

	/**
	 * Whether to highlight a word because it's a real word. It might not be the right one,
	 * but if the player already knows it's wrong then it isn't highlighted. If the dots are
	 * showing, that includes a word with too few or too many new letters.
	 */
	isHighlighted(row) {
		if (this.rowLocked[row] || this.isFinished())
			return true;
		const wrongCount = this.dotsShown && this.getPlacedCount(row) !== this.getRequiredCount(row);
		return this.isNewWord(row) && !this.rowWrong[row] && !wrongCount;
	}

	isEveryLetterPlaced() {
		return !this.cells.includes(NOWHERE);
	}

	/** Whether every letter is used and every word is real. Any solution counts. */
	isSolved() {
		return this.isEveryLetterPlaced() && this.getTargetRows().every(row => this.isNewWord(row));
	}

	/** Whether the player solved the puzzle or gave up. */
	isFinished() {
		return this.solutionShown || this.isSolved();
	}

	/** Give up: put every letter where it goes. */
	showSolution() {
		if (this.isFinished())
			return;
		this.showStartingWord();
		this.cells = [...this.solution];
		this.rowWrong.fill(false);
		this.letterRight.fill(false);
		this.solutionShown = true;
	}

	// ---- hints ----

	/** Whether the player hasn't used a hint yet, and it might tell them something new. */
	isAvailable(hint) {
		if (this.isFinished() || this.usedHints.has(hint) || (hint.needsLetter && !this.startingRowKnown))
			return false;
		switch (hint) {
			case Hint.STARTING_WORD:
				return !this.startingRowKnown;
			case Hint.DOTS:
				return !this.dotsShown && !this.isRequiredCountKnown();
			case Hint.CHECK_PUZZLE:
				return this.sourceRow !== -1 && !this.rowWrong[this.sourceRow]
					&& this.getTargetRows().some(row => this.isWorthChecking(row));
			default:
				return LETTERS.some(letter => this.isAvailableFor(hint, letter));
		}
	}

	/** Whether checking a word would tell the player something they don't already know. */
	isWorthChecking(row) {
		if (this.getPlacedCount(row) === 0 || this.rowLocked[row] || this.rowWrong[row])
			return false;
		// if every letter is known to be right, the only question is whether there should be another one
		const unsure = LETTERS.some(i => this.isOnRow(i, row) && !this.letterRight[i]);
		return unsure || !this.startingRowKnown || !(this.dotsShown || this.isRequiredCountKnown());
	}

	/** Whether the player can use a hint on a letter. */
	isAvailableFor(hint, letter) {
		if (this.usedHints.has(hint) || !this.startingRowKnown || !this.isMovable(letter))
			return false;
		return hint === Hint.PLACE_LETTER || (hint === Hint.FIND_ROW && !this.rowFound[letter]);
	}

	/** Use a hint that isn't about a letter. */
	use(hint) {
		if (hint.needsLetter || !this.isAvailable(hint))
			throw new Error(hint.title);
		this.usedHints.add(hint);
		if (hint === Hint.CHECK_PUZZLE) {
			this.checkPuzzle();
		} else {
			// the word without any dots has to be the starting word, so the dots show that too
			this.showStartingWord();
			if (hint === Hint.DOTS)
				this.dotsShown = true;
		}
	}

	/** Use a hint on a letter. FIND_ROW takes the letter off of a word, unless that's the right word. */
	useOn(hint, letter) {
		if (!hint.needsLetter || !this.isAvailableFor(hint, letter))
			throw new Error(`${hint.title} ${letter}`);
		this.usedHints.add(hint);
		this.matchSolutionToLetters();
		const target = this.solution[letter];
		const row = getRow(target);
		if (hint === Hint.FIND_ROW) {
			this.rowFound[letter] = true;
			if (!this.isOnRow(letter, row))
				this.moveLetter(letter, NOWHERE);
			return;
		}
		// a full word always has a wrong letter, because this one isn't on it yet
		if (!this.isOnRow(letter, row) && this.getLetter(target) === -1 && this.getPlacedCount(row) === MAX_REPLACEMENTS)
			this.moveLetter(LETTERS.find(i => this.isOnRow(i, row) && !this.isRight(i)), NOWHERE);
		this.moveLetter(letter, target);
		this.letterRight[letter] = true;
	}

	/** If the player was taking apart another word, its letters go back. */
	showStartingWord() {
		if (this.sourceRow !== this.startingRow) {
			this.clear();
			this.sourceRow = this.startingRow;
		}
		this.startingRowKnown = true;
	}

	/** The words can't be right if the letters are from the wrong word, so only show that. */
	checkPuzzle() {
		if (this.sourceRow !== this.startingRow) {
			this.rowWrong[this.sourceRow] = true;
			return;
		}
		this.startingRowKnown = true;
		for (const row of this.getTargetRows()) {
			if (this.getPlacedCount(row) === 0 || this.rowLocked[row])
				continue;
			const right = this.getText(row) === this.answers[row].toLowerCase();
			this.rowLocked[row] = right;
			this.rowWrong[row] = !right;
		}
		for (const letter of LETTERS) {
			if (this.isRight(letter))
				this.letterRight[letter] = true;
		}
	}

	isRight(letter) {
		return this.cells[letter] !== NOWHERE && this.matchesSolution(letter, this.cells[letter]);
	}

	matchesSolution(letter, cell) {
		return this.answers[getRow(cell)][getColumn(cell)] === this.puzzle.source[letter].toUpperCase();
	}

	/**
	 * If the source word has a letter twice, the player might have put one of them where
	 * the other one was going to go. That's just as right, so trade them.
	 */
	matchSolutionToLetters() {
		for (const letter of LETTERS) {
			if (this.isRight(letter)) {
				const other = this.solution.indexOf(this.cells[letter]);
				this.solution[other] = this.solution[letter];
				this.solution[letter] = this.cells[letter];
			}
		}
		// the same goes for a letter that's on the right word, but in the wrong place. One trade
		// can make another one worthwhile if the source word has a letter three times.
		while (this.tradeRepeatedLetters());
	}

	/** Trade where two identical letters go, if that means more letters are on the right word. Return false if there's nothing to trade. */
	tradeRepeatedLetters() {
		const count = (letter, cell) => this.isOnRow(letter, getRow(cell)) ? 1 : 0;
		for (let i = 0; i < WORD_LENGTH; i++) {
			for (let j = i + 1; j < WORD_LENGTH; j++) {
				if (this.puzzle.source[i] !== this.puzzle.source[j] || this.rowFound[i] || this.rowFound[j])
					continue;
				const first = this.solution[i], second = this.solution[j];
				if (count(i, second) + count(j, first) > count(i, first) + count(j, second)) {
					this.solution[i] = second;
					this.solution[j] = first;
					return true;
				}
			}
		}
		return false;
	}

	/** Return how many letters go on a word. */
	getRequiredCount(row) {
		return [...this.answers[row]].filter(isUpperCase).length;
	}

	/** Whether other hints already showed how many letters go on each word. */
	isRequiredCountKnown() {
		let pairs = 0;
		for (const row of this.getTargetRows()) {
			const known = this.rowLocked[row] ? this.getRequiredCount(row)
				: LETTERS.filter(i => this.letterRight[i] ? this.isOnRow(i, row)
					: this.rowFound[i] && getRow(this.solution[i]) === row).length;
			if (this.rowLocked[row] && known === 1)
				return true;
			if (known === MAX_REPLACEMENTS)
				pairs++;
		}
		return pairs === 2;
	}

	/**
	 * Return the word that a letter is known to go on, or -1. If the source word repeats that
	 * letter, and the word already has as many of them as it needs, then this one isn't needed.
	 */
	getFoundRow(letter) {
		if (!this.rowFound[letter])
			return -1;
		const row = getRow(this.solution[letter]);
		const same = LETTERS.filter(i => this.puzzle.source[i] === this.puzzle.source[letter]);
		const needed = same.filter(i => getRow(this.solution[i]) === row).length;
		const others = same.filter(i => i !== letter && this.isOnRow(i, row)).length;
		return others >= needed ? -1 : row;
	}
}

// ---- days ----

// A day is a number: how many days it is after January 1, 1970. That way daylight saving
// time doesn't matter.
const MILLIS_PER_DAY = 86400000;
const toDay = (year, month, date) => Date.UTC(year, month, date) / MILLIS_PER_DAY;
/** Return a date whose UTC fields are the day's. */
const toDate = day => new Date(day * MILLIS_PER_DAY);

/** The day of the first puzzle in each level. */
const FIRST_DAY = toDay(2026, 11, 1);

/** Return today where the player is, or the first day if their clock is set before that. */
function getToday() {
	const now = new Date();
	return Math.max(FIRST_DAY, toDay(now.getFullYear(), now.getMonth(), now.getDate()));
}

function formatDay(day) {
	return toDate(day).toLocaleDateString(undefined, { dateStyle: 'long', timeZone: 'UTC' });
}

/** Return the puzzle for a day. After the last puzzle, this starts over with the first one. */
function getPuzzle(level, day) {
	const lines = PUZZLES[level.key];
	return parsePuzzle(lines[(day - FIRST_DAY) % lines.length]);
}

/** Remembers which days' puzzles the player solved in each level. */
const SolvedPuzzles = {
	/** Each level has one number for each month, and each day of the month is one bit of it. */
	getKey(level, day) {
		return `spare-parts-solved-${level.key}-${toDate(day).toISOString().slice(0, 7)}`;
	},

	getBit(day) {
		return 1 << (toDate(day).getUTCDate() - 1);
	},

	/** This is only used if the browser doesn't let the page save anything. */
	unsaved: new Map(),

	read(key) {
		try {
			return Number(localStorage.getItem(key)) | this.unsaved.get(key);
		} catch {
			return this.unsaved.get(key) | 0;
		}
	},

	isSolved(level, day) {
		return (this.read(this.getKey(level, day)) & this.getBit(day)) !== 0;
	},

	setSolved(level, day) {
		const key = this.getKey(level, day);
		const days = this.read(key) | this.getBit(day);
		this.unsaved.set(key, days);
		try {
			localStorage.setItem(key, days);
		} catch {
			// it's remembered until the page closes
		}
	},
};
