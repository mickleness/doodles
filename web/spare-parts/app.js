'use strict';

const $ = id => document.getElementById(id);

const LEVELS = Object.values(Level);
const HINTS = Object.values(Hint);
/** Blue, purple and pink, from the easiest level to the hardest. */
const LEVEL_COLORS = new Map(LEVELS.map((level, i) => [level, Theme.getRoundColor([1, 3, 4][i])]));

const board = new Board($('board'), letterMoved);
const confetti = new Confetti($('confetti'));
const tradingWords = new TradingWords($('trading'), document.querySelector('#start h1'), document.querySelector('#start .links'));

/** The older day the player picked, or null for today. */
let olderDay = null;
let game = null;
/** The day the game is for. */
let gameDay = null;
/** The puzzles the player started, so they can come back to one without losing their progress. */
const games = new Map();
/** The hint the player is picking a letter for, or null. */
let pendingHint = null;
/** The first day of the month that the calendar shows. */
let month = null;

function createElement(name, className, text = '') {
	const element = document.createElement(name);
	if (className)
		element.className = className;
	element.textContent = text;
	return element;
}

/** Return a canvas with a checkmark. The CSS sets its size, and it's painted once it's visible. */
function createCheckMark() {
	const canvas = createElement('canvas');
	canvas.setAttribute('aria-hidden', 'true');
	requestAnimationFrame(() => {
		const size = canvas.clientWidth;
		if (size)
			paintCheckMark(Theme.prepare(canvas), size / 2, size / 2, size * 0.82);
	});
	return canvas;
}

// ---- screens ----

function showScreen(id) {
	confetti.stop();
	board.cancelMove();
	if (game)
		setPendingHint(null);
	for (const screen of document.querySelectorAll('.screen'))
		screen.hidden = screen.id !== id;
	scrollTo(0, 0);
	board.paint();
	if (id === 'start')
		tradingWords.start();
	else
		tradingWords.stop();
}

const getDay = () => olderDay ?? getToday();

/** Let the player pick a level. */
function showStart() {
	refreshStart();
	showScreen('start');
}

/** Describe the level that the pointer is over, or ask the player to pick one if this is null. */
function describeLevel(level) {
	$('level-description').textContent = level?.description ?? 'Select a difficulty level';
}

function refreshStart() {
	const day = getDay(), today = getToday();
	$('start-day').textContent = (day === today ? 'Today \u00b7 ' : '') + formatDay(day);
	$('today').hidden = day === today;
	$('older').disabled = today === FIRST_DAY;
	describeLevel(null);
	$('levels').replaceChildren(...LEVELS.map(level => {
		const button = createElement('button', 'level', level.title);
		button.style.background = LEVEL_COLORS.get(level);
		const solved = SolvedPuzzles.isSolved(level, day);
		if (solved)
			button.append(createCheckMark());
		button.setAttribute('aria-label', `${level.title}. ${level.description}${solved ? '. Solved' : ''}`);
		for (const type of ['pointerenter', 'focus'])
			button.addEventListener(type, () => describeLevel(level));
		for (const type of ['pointerleave', 'blur'])
			button.addEventListener(type, () => describeLevel(null));
		button.addEventListener('click', () => startGame(level, getDay()));
		return button;
	}));
}

function showDay(day) {
	olderDay = day === getToday() ? null : day;
	showStart();
}

function showToday() {
	showDay(getToday());
}

// ---- calendar ----

function showCalendar() {
	const date = toDate(getDay());
	showMonth(toDay(date.getUTCFullYear(), date.getUTCMonth(), 1));
	showScreen('calendar');
}

/** Return 0 if weeks start on Sunday where the player is, or 1 for Monday, and so on. */
function getFirstWeekday() {
	try {
		const locale = new Intl.Locale(navigator.language);
		return (locale.getWeekInfo?.() ?? locale.weekInfo).firstDay % 7;
	} catch {
		return 0;
	}
}

function moveMonth(offset) {
	const date = toDate(month);
	showMonth(toDay(date.getUTCFullYear(), date.getUTCMonth() + offset, 1));
}

function showMonth(newMonth) {
	month = newMonth;
	const date = toDate(month);
	const next = toDay(date.getUTCFullYear(), date.getUTCMonth() + 1, 1);
	const today = getToday();
	$('month').textContent = date.toLocaleDateString(undefined, { month: 'long', year: 'numeric', timeZone: 'UTC' });
	$('previous-month').disabled = month <= FIRST_DAY;
	$('next-month').disabled = next > today;

	const cells = [];
	const firstWeekday = getFirstWeekday();
	const blanks = (date.getUTCDay() - firstWeekday + 7) % 7;
	for (let i = 0; i < 7; i++) {
		const weekday = toDate(month - blanks + i);
		cells.push(createElement('div', 'weekday', weekday.toLocaleDateString(undefined, { weekday: 'short', timeZone: 'UTC' })));
	}
	// always six weeks, so the buttons below don't move
	for (let day = month - blanks; day < month - blanks + 42; day++) {
		if (day < month || day >= next)
			cells.push(createElement('div'));
		else if (day < FIRST_DAY || day > today)
			cells.push(createElement('div', 'later', toDate(day).getUTCDate()));
		else
			cells.push(createDayButton(day, day === today));
	}
	$('days').replaceChildren(...cells);
}

/** Create a button with a dot for each level, which is filled in if the player solved that puzzle. */
function createDayButton(day, isToday) {
	const button = createElement('button', isToday ? 'today' : '', toDate(day).getUTCDate());
	const solved = LEVELS.filter(level => SolvedPuzzles.isSolved(level, day));
	const dots = createElement('span', 'dots');
	dots.append(...LEVELS.map(level => createDot(solved.includes(level) ? level : null)));
	button.append(dots);
	button.setAttribute('aria-label', `${formatDay(day)}. ${solved.length ? 'Solved: ' + solved.map(l => l.title).join(', ') : 'Nothing solved'}`);
	button.addEventListener('click', () => showDay(day));
	return button;
}

function createDot(level) {
	const dot = createElement('span', 'dot');
	if (level)
		dot.style.background = LEVEL_COLORS.get(level);
	return dot;
}

// ---- the game ----

/** Show the puzzle for a day, the way the player left it. If they finished it, this starts it over. */
function startGame(level, day) {
	const key = `${level.key} ${day}`;
	game = games.get(key);
	if (!game || game.isFinished()) {
		game = new SparePartsGame(getPuzzle(level, day), level);
		games.set(key, game);
	}
	gameDay = day;
	board.setGame(game);
	$('subtitle').textContent = `${level.title} \u00b7 ${formatDay(day)}`;
	showScreen('game');
}

/** Take the letters off of the words. If the puzzle is finished, start it over with every hint available. */
function reset() {
	if (game.isFinished()) {
		startGame(game.level, gameDay);
		return;
	}
	game.clear();
	board.cancelMove();
	setPendingHint(null);
}

/** Give up on this puzzle. */
function showSolution() {
	game.showSolution();
	board.cancelMove();
	setPendingHint(null);
}

function letterMoved(move) {
	refresh(move);
	celebrateIfSolved();
}

/** Letters can't move once a puzzle is solved, so this only happens once for each game. */
function celebrateIfSolved() {
	if (!game.isSolved())
		return;
	SolvedPuzzles.setSolved(game.level, gameDay);
	confetti.start();
}

function refresh(move = Move.ALLOWED) {
	const finished = game.isFinished();
	setMessage(getMessage(move));
	$('message').classList.toggle('solved', game.isSolved() && !game.solutionShown);
	$('reset').disabled = !game.canClear() && !finished;
	$('hints-button').textContent = pendingHint ? 'Cancel' : 'Hints';
	$('hints-button').disabled = finished;
	$('more').hidden = !finished;
	$('show-solution').disabled = finished;
	$('board').setAttribute('aria-label', getDescription());
	board.paint();
}

function setMessage(text) {
	$('message').textContent = text;
}

/** Describe the board for screen readers. */
function getDescription() {
	const rows = game.isStartingWordShown() ? game.getTargetRows() : [0, 1, 2, 3];
	const words = rows.map(row => row === game.sourceRow ? game.words[row] : game.getText(row)).join(', ');
	return game.isStartingWordShown() ? `Starting word: ${game.words[game.sourceRow]}. Other words: ${words}` : `Words: ${words}`;
}

function getMessage(move) {
	if (game.solutionShown)
		return "Here's the solution";
	if (pendingHint)
		return pendingHint === Hint.FIND_ROW ? 'Click a letter to find its word' : 'Click a letter to place it';
	if (move === Move.LOCKED)
		return "That's already right, so it's locked";
	if (move === Move.OTHER_SOURCE)
		return 'To take apart another word, click Reset first';
	if (move === Move.SAME_LETTER)
		return 'That letter is already there';
	if (move === Move.ROW_FULL)
		return "A word can't have more than 2 new letters";
	if (game.isSolved())
		// the board already says "Good Job!"
		return game.usedHints.size ? '' : 'Solved without any hints!';
	if (board.selected !== -1)
		return 'Now click where it goes';
	for (const row of game.getTargetRows()) {
		// a word with 1 new letter might be waiting for another one
		const finished = game.isEveryLetterPlaced() || game.getPlacedCount(row) === MAX_REPLACEMENTS;
		if (finished && !game.isNewWord(row))
			return `${game.getText(row).toUpperCase()} isn't a word`;
	}
	return game.isStartingWordShown() ? 'Use every letter to make three new words' : 'Take one word apart to change the other three';
}

// ---- hints ----

/** Show the hints. While the player is picking a letter, this cancels that instead. */
function hintsClicked() {
	if (pendingHint) {
		setPendingHint(null);
		return;
	}
	// leave out the ones that the level already gave them
	$('hint-list').replaceChildren(...HINTS.filter(hint => !game.level.givenHints.includes(hint)).map(hint => {
		const item = createElement('div');
		const button = createElement('button', '', hint.title);
		const description = getHintDescription(hint);
		button.disabled = !game.isAvailable(hint);
		button.addEventListener('click', () => {
			$('hints').close();
			hintClicked(hint);
		});
		item.append(button);
		if (game.usedHints.has(hint)) {
			button.append(createCheckMark());
			button.setAttribute('aria-label', `${hint.title}. ${description}`);
		} else {
			item.append(createElement('p', 'dim', description));
		}
		return item;
	}));
	showDialog('hints');
}

function getHintDescription(hint) {
	if (game.usedHints.has(hint))
		return 'Already used';
	if (hint === Hint.DOTS && !game.isStartingWordShown())
		return 'Also reveals the starting word';
	if (game.isAvailable(hint))
		return hint.description;
	if (hint.needsLetter && !game.isStartingWordShown())
		return 'Needs the starting word';
	if (hint === Hint.CHECK_PUZZLE)
		return 'Place a letter first';
	return 'Already revealed';
}

/** Use a hint, or start picking a letter for it. */
function hintClicked(hint) {
	board.cancelMove();
	if (hint.needsLetter) {
		setPendingHint(hint);
		return;
	}
	const wasShown = game.isStartingWordShown();
	game.use(hint);
	setPendingHint(null);
	if (hint === Hint.CHECK_PUZZLE) {
		board.wrongBlinker.start();
		if (!game.isFinished())
			setMessage((wasShown || !game.isStartingWordShown() ? '' : 'Right starting word! ') + getCheckMessage());
	}
}

/** Say how many whole words are right, so the marks under letters aren't mistaken for that. */
function getCheckMessage() {
	if (!game.isStartingWordShown())
		return "That's the wrong word to take apart";
	const count = game.rowLocked.filter(locked => locked).length;
	return count === 0 ? 'No words are right yet' : count === 1 ? '1 word is right' : `${count} words are right`;
}

function setPendingHint(hint) {
	pendingHint = hint;
	if (hint)
		board.startPicking(letter => game.isAvailableFor(hint, letter), letterPicked);
	else
		board.stopPicking();
	refresh();
}

function letterPicked(letter) {
	const hint = pendingHint;
	if (letter !== -1)
		game.useOn(hint, letter);
	setPendingHint(null);
	if (letter === -1)
		return;
	if (hint === Hint.FIND_ROW && game.cells[letter] !== NOWHERE) {
		// nothing moved, so say why
		board.startConfirming(getRow(game.cells[letter]));
		setMessage(`${game.puzzle.source[letter].toUpperCase()} is already on the right word`);
	}
	celebrateIfSolved();
}

// ---- dialogs and buttons ----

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
}
for (const button of document.querySelectorAll('[data-dialog]'))
	button.addEventListener('click', () => showDialog(button.dataset.dialog));

const CLICKS = {
	'today': showToday, 'older': showCalendar,
	'menu-today': showToday, 'menu-older': showCalendar, 'menu-level': showStart, 'show-solution': showSolution,
	'previous-month': () => moveMonth(-1), 'next-month': () => moveMonth(1), 'calendar-back': showStart,
	'reset': reset, 'hints-button': hintsClicked, 'more': showStart,
	// the address isn't in the page, so programs that collect addresses for spam are less likely to find it
	'email': () => { location.href = `mailto:${['jeremy.wood', 'mac.com'].join('@')}`; },
};
for (const [id, onClick] of Object.entries(CLICKS))
	$(id).addEventListener('click', onClick);

for (const [id, items] of [['level-rules', LEVELS], ['hint-rules', HINTS]])
	$(id).append(...items.map(item => createElement('li', '', `${item.title}: ${item.description}`)));
$('legend').append(...LEVELS.map(level => {
	const item = createElement('span', '', level.title);
	item.prepend(createDot(level));
	return item;
}));

// the page might have been open since yesterday
document.addEventListener('visibilitychange', () => {
	if (!document.hidden && !$('start').hidden)
		refreshStart();
});

// text on a canvas doesn't wait for its font
Promise.all([document.fonts.load('700 30px Blinker'), document.fonts.load('30px "Changa One"')]).finally(showStart);
