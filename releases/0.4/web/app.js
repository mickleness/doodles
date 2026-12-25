'use strict';

// Connects the game to the page: input, messages, dialogs, and switching between screens.

const ENTER = 'Enter';
const DELETE = 'Backspace';
const KEY_ROWS = [[...'QWERTYUIOP'], [...'ASDFGHJKL'], [ENTER, ...'ZXCVBNM', DELETE]];
/** The number of possible answers is only shown when it's less than this. */
const MAX_POSSIBLE_ANSWERS = 50;
/** How long the player has to see how the game ended before the next screen. */
const GAME_OVER_DELAY = 2200;
const SLIDE_TIME = 380;
const TOAST_TIME = 3000;

const $ = id => document.getElementById(id);

const drifting = new DriftingWords($('drifting'));
const board = new Board($('board'));
const progress = new ProgressPie($('progress'));
const finalProgress = new ProgressPie($('final-progress'));
const keys = new Map();

let game = null;
let typed = '';
/** Keys pressed during an animation, which are handled once it finishes. */
let pendingKeys = [];
let gameOverTimer = 0;

// MARK: Screens

function showScreen(name) {
	for (const screen of document.querySelectorAll('.screen'))
		screen.hidden = screen.id !== name;
	if (name === 'game')
		drifting.stop();
	else
		drifting.start();
}

function startGame(newGame = new Game()) {
	clearTimeout(gameOverTimer);
	game = newGame;
	typed = '';
	pendingKeys = [];
	hint.close();
	toast.close();
	showScreen('game');
	// keys go to the game, not to the button that was just clicked
	document.activeElement?.blur();
	board.setGame(game);
	setMessage('');
	progress.setSolvedCount(game.solvedWords.length, false);
	showRound();
	updateStatus();
}

/** Show the result of the game. */
function showGameOver() {
	const won = game.status === 'won';
	const count = game.solvedWords.length;
	$('result').textContent = won ? 'You won!' : 'Game over';
	$('final-words').hidden = !won;
	$('final-words').replaceChildren(...game.solvedWords.map((word, round) => {
		const row = document.createElement('div');
		row.setAttribute('aria-label', word);
		row.setAttribute('role', 'img');
		row.style.setProperty('--color', Theme.getRoundColor(round));
		row.append(...[...word].map(letter => {
			const tile = document.createElement('span');
			tile.textContent = letter;
			return tile;
		}));
		return row;
	}));
	$('final-pie').hidden = won;
	$('final-count').textContent = `${count}/${WORD_COUNT} solved`;
	$('detail').textContent = won ? `Solved in ${game.guessCount} guesses` : `The word was ${game.word}`;
	$('play-again').style.setProperty('--color', Theme.getRoundColor(game.round));
	showScreen('game-over');
	finalProgress.setSolvedCount(count, false);
}

// MARK: The game

function setMessage(text) {
	$('message').textContent = text;
}

/** Update everything outside the board that depends on the round. */
function showRound() {
	$('round').textContent = `Round ${game.round + 1}`;
	updateKeys();
	updateHintButton();
	showPossibleAnswers();
}

function updateKeys() {
	const marks = game.getLetterMarks();
	$('keyboard').style.setProperty('--color', Theme.getRoundColor(game.round));
	const names = ['absent', 'present', 'correct'];
	for (const [key, button] of keys) {
		button.dataset.mark = names[marks.get(key)] ?? '';
		if (key.length === 1)
			button.ariaLabel = marks.has(key) ? `${key}, ${names[marks.get(key)]}` : key;
	}
}

/** Show how many words the player has narrowed it down to, once there aren't many. */
function showPossibleAnswers() {
	const count = game.status === 'playing' ? game.getPossibleWords().length : Infinity;
	$('possible').textContent = count < MAX_POSSIBLE_ANSWERS ? `Possible Answers: ${count}` : '';
}

/** Whether a game is in progress and has clues to base a hint on. */
function canShowHint() {
	return game.status === 'playing' && game.guesses.length > 0;
}

function updateHintButton() {
	$('show-hint').disabled = !canShowHint();
}

function updateStatus() {
	const count = game.solvedWords.length;
	updateHintButton();
	showPossibleAnswers();
	progress.setSolvedCount(count, true);
	$('solved-count').textContent = `${count}/${WORD_COUNT} solved`;
	if (game.isOver) {
		setMessage(game.status === 'won' ? 'You won!' : `Game over! The word was ${game.word}.`);
		gameOverTimer = setTimeout(showGameOver, GAME_OVER_DELAY);
	}
}

/** Handle a letter, ENTER or DELETE. */
function press(key) {
	if (board.isBusy) {
		pendingKeys.push(key);
		return;
	}
	if (game.status !== 'playing')
		return;
	if (key === ENTER) {
		submit();
		return;
	}
	if (key === DELETE)
		typed = typed.slice(0, -1);
	else if (typed.length < WORD_LENGTH)
		typed += key;
	setMessage('');
	board.setTyped(typed);
}

function submit() {
	if (typed.length < WORD_LENGTH || !isWord(typed)) {
		setMessage(typed.length < WORD_LENGTH ? 'Not enough letters'
			: `${typed} isn't in the word list. Try another word.`);
		board.playSquash();
		return;
	}
	if (game.isGuessed(typed)) {
		setMessage('You already used this word, you cannot use it twice.');
		board.playSquash();
		return;
	}
	setMessage('');
	game.guess(typed);
	typed = '';
	if (game.status === 'solved' || game.status === 'won')
		board.playSolved(guessRevealed);
	else
		board.playReveal(guessRevealed);
}

function guessRevealed() {
	updateKeys();
	updateStatus();
	describeGuess();
	if (game.replacedWord)
		toast.open(`I was thinking of ${game.replacedWord}, but that works too!`, Theme.getRoundColor(game.round));
	if (game.status === 'solved') {
		setMessage('Solved!');
		board.playRoll(rollOver);
	} else {
		handlePendingKeys();
	}
}

function rollOver() {
	game.rollOver();
	board.playRecolor(() => {
		showRound();
		setMessage('');
		handlePendingKeys();
	});
}

/** Catch up on any keys that were pressed during an animation. */
function handlePendingKeys() {
	while (pendingKeys.length > 0 && !board.isBusy)
		press(pendingKeys.shift());
}

/** Tell screen readers about the newest guess, because they can't see the board. */
function describeGuess() {
	const names = ['not in the word', 'in the wrong place', 'correct'];
	const guess = game.guesses.at(-1);
	$('description').textContent = game.marks.at(-1).map((mark, i) => `${guess[i]} ${names[mark]}`).join(', ');
}

// MARK: Hints and messages that slide

/** Show text where every five-letter word in capitals stands out. */
function setEmphasizedText(element, text) {
	element.replaceChildren(...text.split(/\b([A-Z]{5})\b/).map((part, i) => {
		if (i % 2 === 0)
			return part;
		const word = document.createElement('b');
		word.textContent = part;
		return word;
	}));
}

/** A box that slides in from the right of the page, and out to the left. */
class SlidingBox {
	#element;
	#animation = null;
	/** Whether the box is waiting to be dismissed. */
	isOpen = false;

	constructor(element) {
		this.#element = element;
	}

	open(text) {
		this.isOpen = true;
		this.#element.hidden = false;
		setEmphasizedText(this.#element.querySelector('p'), text);
		this.#slide('100vw', '0', 'cubic-bezier(0.22, 0.6, 0.36, 1)');
	}

	/** Slide away. This returns false if the box wasn't open. */
	dismiss() {
		if (!this.isOpen)
			return false;
		this.isOpen = false;
		this.#slide('0', '-100vw', 'cubic-bezier(0.55, 0, 0.9, 0.6)').onfinish = () => this.close();
		return true;
	}

	/** Hide immediately. */
	close() {
		this.isOpen = false;
		this.#animation?.cancel();
		this.#element.hidden = true;
	}

	#slide(from, to, easing) {
		this.#animation?.cancel();
		this.#animation = this.#element.animate(
			[{ transform: `translateX(${from})` }, { transform: `translateX(${to})` }],
			{ duration: SLIDE_TIME, easing, fill: 'forwards' });
		return this.#animation;
	}
}

const hint = new SlidingBox($('hint'));

const toast = new class extends SlidingBox {
	#timer = 0;

	/** @param color the color of the box's outline. */
	open(text, color) {
		$('toast').style.setProperty('--color', color);
		super.open(text);
		clearTimeout(this.#timer);
		this.#timer = setTimeout(() => this.dismiss(), SLIDE_TIME + TOAST_TIME);
	}

	close() {
		clearTimeout(this.#timer);
		super.close();
	}
}($('toast'));

function showHint() {
	if (canShowHint() && !board.isBusy && !hint.isOpen)
		hint.open(Hints.create(game));
}

// MARK: Input

function createKeyboard() {
	$('keyboard').replaceChildren(...KEY_ROWS.map(row => {
		const element = document.createElement('div');
		element.append(...row.map(key => {
			const button = document.createElement('button');
			button.textContent = key === ENTER ? 'ENTER' : key === DELETE ? 'DEL' : key;
			button.className = key.length === 1 ? 'key' : 'key wide';
			button.addEventListener('click', () => press(key));
			keys.set(key, button);
			return button;
		}));
		return element;
	}));
}

/** Any click dismisses a hint, and does nothing else. */
addEventListener('click', e => {
	if (hint.dismiss()) {
		e.preventDefault();
		e.stopPropagation();
	}
}, true);

// keep typing in the game after a button is clicked
$('game').addEventListener('mousedown', e => e.preventDefault());

addEventListener('keydown', e => {
	if (e.metaKey || e.ctrlKey || e.altKey || document.querySelector('dialog[open]'))
		return;
	// the key that dismisses a hint does nothing else
	if (hint.dismiss()) {
		e.preventDefault();
		return;
	}
	// Return clicks a button that was selected with the Tab key
	const onButton = document.activeElement instanceof HTMLButtonElement;
	if (!$('game').hidden) {
		if (/^[a-z]$/i.test(e.key))
			press(e.key.toUpperCase());
		else if (e.key === DELETE || e.key === 'Delete')
			press(DELETE);
		else if (e.key === ENTER && !onButton)
			press(ENTER);
		else
			return;
		e.preventDefault();
	} else if (e.key === ENTER && !onButton) {
		e.preventDefault();
		startGame();
	}
});

function showDialog(id) {
	document.querySelector('dialog[open]')?.close();
	$(id).showModal();
}

for (const dialog of document.querySelectorAll('dialog')) {
	// clicks on the dialog itself, not on something in it, are on the area around its content
	dialog.addEventListener('click', e => {
		if (e.target === dialog || e.target.closest('[data-close]'))
			dialog.close();
	});
	// give the keyboard back to the game
	dialog.addEventListener('close', () => document.activeElement?.blur());
}
for (const button of document.querySelectorAll('[data-dialog]'))
	button.addEventListener('click', () => showDialog(button.dataset.dialog));
for (const button of document.querySelectorAll('[data-new-game]'))
	button.addEventListener('click', () => startGame());
$('show-hint').addEventListener('click', showHint);
// the address isn't in the page, so programs that collect addresses for spam are less likely to find it
$('email').addEventListener('click', () => {
	location.href = `mailto:${['jeremy.wood', 'mac.com'].join('@')}`;
});

createKeyboard();
// text on a canvas doesn't wait for its font
document.fonts.load('700 30px Blinker').finally(() => showScreen('start'));
