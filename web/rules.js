'use strict';

// The rules of the game. Nothing in this file depends on the page.
// ANSWERS and GUESSES come from words.js, which build-web.sh makes from the word lists.

const WORD_LENGTH = 5;
/** How many words the player has to solve to win. */
const WORD_COUNT = 5;
const MAX_ROWS = 5;

/** How a letter compares to the word, from least to most informative. */
const Mark = Object.freeze({ ABSENT: 0, PRESENT: 1, CORRECT: 2 });

const answerSet = new Set(ANSWERS);
/** Often obscure words that are accepted as guesses, but that a game never picks. */
const guessOnlySet = new Set(GUESSES.filter(word => !answerSet.has(word)));

function isWord(word) {
	return answerSet.has(word) || guessOnlySet.has(word);
}

function pickRandom(list) {
	return list[Math.floor(Math.random() * list.length)];
}

/**
 * Compare a guess to a word. If a guess repeats a letter more often than the word does,
 * then the extra letters are absent.
 */
function score(guess, word) {
	const marks = new Array(WORD_LENGTH).fill(Mark.ABSENT);
	const unmatched = [...word];
	for (let i = 0; i < WORD_LENGTH; i++) {
		if (guess[i] === word[i]) {
			marks[i] = Mark.CORRECT;
			unmatched[i] = null;
		}
	}
	for (let i = 0; i < WORD_LENGTH; i++) {
		const match = marks[i] === Mark.CORRECT ? -1 : unmatched.indexOf(guess[i]);
		if (match >= 0) {
			marks[i] = Mark.PRESENT;
			unmatched[match] = null;
		}
	}
	return marks;
}

/**
 * A game of Rollover.
 *
 * The player has to solve five random words, one per round, on a board that holds five
 * guesses. Each time a word is solved the board "rolls over": the oldest guess (the top
 * row) and the newest guess (the solved word) are discarded, and every remaining guess is
 * scored against the next word as a free clue. The game is lost when the last row is
 * filled without solving a word.
 *
 * The game never picks an obscure word, but when the board is nearly full and only one
 * familiar word is possible, the player may solve the round with an obscure word that
 * fits every clue.
 */
class Game {
	/** With this many empty rows or fewer, an obscure word may be accepted. */
	static LENIENT_ROWS = 2;

	/** 'playing', 'solved' (call rollOver() next), 'won' or 'lost'. */
	status = 'playing';
	/** The guesses on the board, from top to bottom. */
	guesses = [];
	/** The words solved so far, including the current one if it was just solved. */
	solvedWords = [];
	/** If the last guess was accepted instead of the word the game picked, that word. */
	replacedWord = null;
	/** The number of words that were solved before the current one. */
	round = 0;
	/** The number of guesses so far, including those that are no longer on the board. */
	guessCount = 0;
	/** Every guess in this game, including those that are no longer on the board. */
	#guessedWords = new Set();
	/** The words that were replaced by an obscure word, which the player was told about. */
	#replacedWords = new Set();
	#chooseWord;

	/** @param chooseWord picks each word from the ones that are allowed. */
	constructor(chooseWord = pickRandom) {
		this.#chooseWord = chooseWord;
		this.#pickWord();
	}

	get emptyRowCount() {
		return MAX_ROWS - this.guesses.length;
	}

	get isOver() {
		return this.status === 'won' || this.status === 'lost';
	}

	/** The marks of each guess on the board. */
	get marks() {
		return this.guesses.map(guess => score(guess, this.word));
	}

	/** Add a guess to the board. The caller has to check that it's a word that wasn't already guessed. */
	guess(guess) {
		if (this.status !== 'playing' || guess.length !== WORD_LENGTH)
			throw new Error(`can't guess ${guess} when ${this.status}`);
		this.replacedWord = null;
		if (this.#canReplaceWord(guess)) {
			this.replacedWord = this.word;
			this.word = guess;
		}
		this.guesses.push(guess);
		this.#guessedWords.add(guess);
		this.guessCount++;
		if (guess === this.word) {
			this.solvedWords.push(guess);
			this.status = this.solvedWords.length === WORD_COUNT ? 'won' : 'solved';
		} else if (this.emptyRowCount === 0) {
			this.status = 'lost';
		}
	}

	/**
	 * Whether to accept an obscure word as the answer. If several candidates are left then
	 * the player still has to narrow them down, so an obscure word isn't a shortcut.
	 */
	#canReplaceWord(guess) {
		return this.emptyRowCount <= Game.LENIENT_ROWS && guessOnlySet.has(guess) && this.fitsClues(guess)
			&& this.getPossibleWords().length === 1;
	}

	/** Discard the first and last guesses and move on to the next round. */
	rollOver() {
		if (this.status !== 'solved')
			throw new Error(`can't roll over when ${this.status}`);
		if (this.replacedWord)
			this.#replacedWords.add(this.replacedWord);
		this.guesses.pop();
		// the first guess on an empty board might be right, and then this does nothing
		this.guesses.shift();
		this.round++;
		this.status = 'playing';
		this.#pickWord();
	}

	/** Pick a word that the player can still guess. */
	#pickWord() {
		this.word = this.#chooseWord(ANSWERS.filter(word => !this.#isUsed(word)));
	}

	/** Whether the player already guessed a word in this game, so they can't guess it again. */
	isGuessed(word) {
		return this.#guessedWords.has(word);
	}

	/** Whether the player already guessed or was told a word in this game, so it can't be the answer. */
	#isUsed(word) {
		return this.isGuessed(word) || this.#replacedWords.has(word);
	}

	/** Whether a word fits every guess on the board. */
	fitsClues(word) {
		return this.guesses.every(guess => String(score(guess, word)) === String(score(guess, this.word)));
	}

	/** Every word that could be the current answer, judging by the guesses on the board. */
	getPossibleWords() {
		return ANSWERS.filter(word => !this.#isUsed(word) && this.fitsClues(word));
	}

	/** The best mark for each letter used on the board. */
	getLetterMarks() {
		const best = new Map();
		this.marks.forEach((marks, row) => marks.forEach((mark, i) => {
			const letter = this.guesses[row][i];
			best.set(letter, Math.max(mark, best.get(letter) ?? mark));
		}));
		return best;
	}
}

/**
 * What the guesses on the board prove about where letters can go. This only uses the
 * marks, not the word list, so it never reveals anything the player couldn't work out.
 */
class Clues {
	/** The letter in each column that is known to be correct. */
	#known = new Array(WORD_LENGTH).fill(null);
	/** The letters that are known not to be in each column. */
	#excluded = Array.from({ length: WORD_LENGTH }, () => new Set());
	/** The fewest times each letter can be in the word. This only has letters that are in it. */
	#fewest = new Map();
	/** The most times each letter can be in the word, if there's a limit. */
	#most = new Map();

	constructor(game) {
		game.marks.forEach((marks, row) => this.#add(game.guesses[row], marks));
	}

	#add(guess, marks) {
		const found = new Map();
		marks.forEach((mark, column) => {
			const letter = guess[column];
			if (mark !== Mark.ABSENT)
				found.set(letter, (found.get(letter) ?? 0) + 1);
			if (mark === Mark.CORRECT)
				this.#known[column] = letter;
			else
				this.#excluded[column].add(letter);
		});
		for (const [letter, count] of found)
			this.#fewest.set(letter, Math.max(count, this.#fewest.get(letter) ?? 0));
		// a guess that has a letter too many times shows exactly how many there are
		marks.forEach((mark, column) => {
			const letter = guess[column];
			if (mark === Mark.ABSENT)
				this.#most.set(letter, Math.min(this.#most.get(letter) ?? Infinity, found.get(letter) ?? 0));
		});
	}

	/** How many times a letter is known to be in the word. */
	getKnownCount(letter) {
		return this.#fewest.get(letter) ?? 0;
	}

	/** Whether a letter is 'certain' or 'impossible' in a column, or 'unknown'. */
	getPlacement(letter, column) {
		if (!this.#canFill('', { letter, column, present: true }))
			return 'impossible';
		if (!this.#canFill('', { letter, column, present: false }))
			return 'certain';
		return 'unknown';
	}

	/** Whether some way to finish a word would fit every clue. */
	canStartWith(start) {
		for (let i = 0; i < start.length; i++) {
			if (!this.#canUse(start[i], start.slice(0, i)))
				return false;
		}
		return this.#canFill(start, null);
	}

	/**
	 * Whether the rest of the columns can be filled without contradicting a clue.
	 *
	 * @param start the columns so far. A '.' is a letter that there aren't any clues about.
	 * @param test a column that must, or must not, have a letter.
	 */
	#canFill(start, test) {
		const column = start.length;
		if (column === WORD_LENGTH)
			return [...this.#fewest].every(([letter, count]) => countLetter(start, letter) >= count);
		const canContinueWith = letter => this.#canUse(letter, start) && this.#canFill(start + letter, test);
		const testing = test?.column === column;
		if (testing && test.present)
			return canContinueWith(test.letter);
		return [...this.#fewest.keys()].some(letter => !(testing && letter === test.letter) && canContinueWith(letter))
			|| (this.#known[column] === null && this.#canFill(start + '.', test));
	}

	#canUse(letter, start) {
		const column = start.length;
		return (this.#known[column] ?? letter) === letter && !this.#excluded[column].has(letter)
			&& countLetter(start, letter) < (this.#most.get(letter) ?? WORD_LENGTH);
	}
}

function countLetter(word, letter) {
	return word.split(letter).length - 1;
}

/** Suggests a few words, but never the answer. */
const Hints = {
	SUGGESTION_COUNT: 3,
	/** With fewer possible words than this, hints help to narrow them down. */
	MIN_RANDOM_WORDS: 8,

	create(game) {
		const possibleWords = game.getPossibleWords();
		const lastGuess = game.emptyRowCount === 1;
		const narrow = lastGuess || possibleWords.length < Hints.MIN_RANDOM_WORDS;
		const [a, b, c] = narrow ? Hints.getNarrowingWords(game, possibleWords)
			: Hints.shuffle(possibleWords.filter(word => word !== game.word));
		// on the last guess, guessing one of these would lose the game
		const introduction = lastGuess ? 'Think about the letters in'
			: narrow ? 'To narrow it down, try' : 'If I were you, I might try guessing';
		return `${introduction} ${a}, ${b}, or ${c}`;
	},

	/**
	 * Return the words that would rule out the most possible words, and preferably find
	 * letters the player is missing.
	 */
	getNarrowingWords(game, possibleWords) {
		// if a possible word were suggested, the player could tell the answer is one of the others
		const excluded = new Set([...possibleWords, game.word]);
		const clues = new Clues(game);
		// words that are equally good stay in random order
		return Hints.shuffle(ANSWERS.filter(word => !excluded.has(word) && !game.isGuessed(word)))
			.map(word => ({
				word,
				remaining: Hints.countRemaining(word, possibleWords),
				discoveries: Hints.countDiscoveries(word, game.word, clues),
			}))
			.sort((a, b) => a.remaining - b.remaining || b.discoveries - a.discoveries)
			.slice(0, Hints.SUGGESTION_COUNT).map(({ word }) => word);
	},

	/**
	 * Return how many letters of the answer a guess would reveal for the first time. If the
	 * player has already found every letter, this is how many it would put in the right place
	 * for the first time.
	 */
	countDiscoveries(guess, answer, clues) {
		let newLetters = 0;
		let foundAll = true;
		for (const letter of new Set(answer)) {
			const known = clues.getKnownCount(letter);
			const count = countLetter(answer, letter);
			foundAll &&= known >= count;
			newLetters += Math.max(0, Math.min(countLetter(guess, letter), count) - known);
		}
		if (!foundAll)
			return newLetters;
		return [...guess].filter((letter, column) => letter === answer[column]
			&& clues.getPlacement(letter, column) !== 'certain').length;
	},

	/**
	 * Return a number that is lower the more a guess is expected to narrow down the possible
	 * words: how many would still be possible, added up for every word that could be the answer.
	 */
	countRemaining(guess, possibleWords) {
		const counts = new Map();
		for (const word of possibleWords) {
			// once a word is guessed there's nothing left to work out
			if (word === guess)
				continue;
			const marks = String(score(guess, word));
			counts.set(marks, (counts.get(marks) ?? 0) + 1);
		}
		return [...counts.values()].reduce((sum, count) => sum + count * count, 0);
	},

	shuffle(list) {
		const result = [...list];
		for (let i = result.length - 1; i > 0; i--) {
			const j = Math.floor(Math.random() * (i + 1));
			[result[i], result[j]] = [result[j], result[i]];
		}
		return result;
	},
};
