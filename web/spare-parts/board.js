'use strict';

// Shows the four words, and lets the player move letters. They can drag a letter, or tap it and
// then tap where it goes. This is a port of
// SparePartsBoard.java, with narrower sides so the tiles are bigger on phones.

const TILE = 68;
const PITCH = TILE + 8;
const ARC = 10;
/** The width of the edges that make a tile look raised. */
const BEVEL = 1;
/** The space on each side of the tiles, for hints. */
const SIDE = 62;
/** The size of the letters beside the word they go on. */
const SMALL_TILE = 32;
const DOT = 10;
const MARK = 28;
const SMALL_MARK = 18;
const TOP = 12;
/** The top of the first word below the starting word. */
const WORDS_TOP = TOP + TILE + 44;
const BOARD_WIDTH = 2 * SIDE + WORD_LENGTH * PITCH - (PITCH - TILE);
const BOARD_HEIGHT = WORDS_TOP + 3 * PITCH + 8;
const MARK_X = BOARD_WIDTH - 4 - MARK / 2;

const LETTER_COLOR = Theme.getRoundColor(3);
const NEW_WORD_COLOR = Theme.getRoundColor(1);
const RIGHT_COLOR = Theme.getRoundColor(2);
const WRONG_COLOR = Theme.getRoundColor(4);
const WORD_TILE = '#3A3A3C';
const KEY_COLOR = '#818384';
/** How many pixels the pointer can move during a tap. More than that is a drag. Fingers are less steady than a mouse. */
const MOUSE_SLOP = 4;
const TOUCH_SLOP = 10;
const BLINK_COUNT = 3;
const BLINK_MILLIS = 220;

/** Counts down while something blinks. */
class Blinker {
	constructor(repaint) {
		this.repaint = repaint;
		this.left = 0;
	}

	start() {
		this.stop();
		this.left = 2 * BLINK_COUNT - 1;
		this.timer = setInterval(() => {
			if (--this.left <= 0)
				this.stop();
			this.repaint();
		}, BLINK_MILLIS);
		this.repaint();
	}

	stop() {
		clearInterval(this.timer);
		this.left = 0;
	}

	isOdd() {
		return this.left % 2 === 1;
	}
}

class Board {
	/** @param onMove called after the player moves or selects a letter, with the reason if a move wasn't allowed. */
	constructor(canvas, onMove) {
		this.canvas = canvas;
		this.onMove = onMove;
		this.game = null;
		/** The letter the player tapped, which goes wherever they tap next, or -1. */
		this.selected = -1;
		/** Where the pointer went down, and the movable letter there or -1. This is null if it isn't down, or after a drag starts. */
		this.press = null;
		/** The letter being dragged, or -1. */
		this.dragged = -1;
		/** The top left corner of the dragged letter, and where the pointer is in it. */
		this.dragX = this.dragY = this.offsetX = this.offsetY = 0;
		/** Decides which letters the player can pick for a hint, or null if they aren't picking one. */
		this.pickable = null;
		this.onPick = null;
		/** The marks beside the wrong words are visible except for the odd parts of this. */
		this.wrongBlinker = new Blinker(() => this.paint());
		/** The outline around a word that already has the right letter is only visible in the odd parts of this. */
		this.confirmBlinker = new Blinker(() => this.paint());
		this.confirmedRow = 0;

		canvas.addEventListener('pointerdown', e => {
			if (e.button !== 0 || !e.isPrimary)
				return;
			e.preventDefault();
			const p = this.toPoint(e);
			if (this.pickable) {
				this.pick(p);
			} else {
				this.startPress(p, e);
				// keep getting events if the pointer leaves the board
				if (this.press)
					canvas.setPointerCapture(e.pointerId);
			}
		});
		canvas.addEventListener('pointermove', e => {
			if (!e.isPrimary)
				return;
			const p = this.toPoint(e);
			if (this.press)
				this.startDragIfMoved(e);
			if (this.dragged !== -1)
				this.moveDrag(p);
			else if (!this.press)
				this.updateCursor(p);
		});
		canvas.addEventListener('pointerup', e => {
			if (!e.isPrimary || (!this.press && this.dragged === -1))
				return;
			const p = this.toPoint(e);
			if (this.press)
				this.startDragIfMoved(e);
			if (this.press) {
				this.tap(this.press);
			} else {
				this.moveDrag(p);
				this.drop();
			}
			this.updateCursor(p);
		});
		canvas.addEventListener('pointercancel', e => {
			if (!e.isPrimary || (!this.press && this.dragged === -1))
				return;
			this.cancelMove();
			this.onMove(Move.ALLOWED);
		});
		new ResizeObserver(() => this.paint()).observe(canvas);
	}

	toPoint(e) {
		const r = this.canvas.getBoundingClientRect();
		const scale = BOARD_WIDTH / r.width;
		return { x: (e.clientX - r.left) * scale, y: (e.clientY - r.top) * scale };
	}

	setGame(game) {
		this.game = game;
		this.wrongBlinker.stop();
		this.confirmBlinker.stop();
		this.cancelMove();
	}

	/** Let the player pick a letter for a hint, instead of moving one. onPick gets -1 if they click something else. */
	startPicking(pickable, onPick) {
		this.cancelMove();
		this.pickable = pickable;
		this.onPick = onPick;
		this.paint();
	}

	stopPicking() {
		this.pickable = this.onPick = null;
		this.paint();
	}

	pick(p) {
		const letter = this.getLetterAt(p);
		this.onPick(letter !== -1 && this.pickable(letter) ? letter : -1);
	}

	/** Blink an outline around a word, to show that a letter is already on the right one. */
	startConfirming(row) {
		this.confirmedRow = row;
		this.confirmBlinker.start();
	}

	/** Put the letter that's being dragged back where it was, and deselect the one that's selected. */
	cancelMove() {
		this.press = null;
		this.selected = this.dragged = -1;
		this.game?.releaseSource();
		this.paint();
	}

	// ---- layout. A rectangle is { x, y, size } because tiles are square ----

	/** Return the top of a word. They're evenly spaced until the player knows which one goes above the others. */
	getTop(row) {
		const source = this.game.sourceRow;
		if (!this.game.isStartingWordShown())
			return TOP + row * (WORDS_TOP + 2 * PITCH - TOP) / 3;
		return row === source ? TOP : WORDS_TOP + (row < source ? row : row - 1) * PITCH;
	}

	getBounds(cell) {
		return { x: SIDE + getColumn(cell) * PITCH, y: this.getTop(getRow(cell)), size: TILE };
	}

	getSourceBounds(letter) {
		return this.getBounds(toCell(this.game.sourceRow, letter));
	}

	/** Return where a letter is when it isn't being dragged. */
	getLetterBounds(letter) {
		const cell = this.game.cells[letter];
		if (cell !== NOWHERE)
			return this.getBounds(cell);
		const row = this.game.getFoundRow(letter);
		return row === -1 ? this.getSourceBounds(letter) : this.getSideBounds(letter, row);
	}

	/** Return where a letter waits beside the word it goes on. */
	getSideBounds(letter, row) {
		const waiting = LETTERS.filter(i => this.game.cells[i] === NOWHERE && this.game.getFoundRow(i) === row);
		const spacing = SMALL_TILE + 4;
		const top = this.getTop(row) + TILE / 2 - (waiting.length * spacing - 4) / 2;
		return { x: SIDE - 14 - SMALL_TILE, y: top + waiting.indexOf(letter) * spacing, size: SMALL_TILE };
	}

	/** Return the tile at a point, no matter which letter is on top, or NOWHERE. */
	getCellAt(p) {
		for (let cell = 0; cell < 4 * WORD_LENGTH; cell++) {
			if (contains(this.getBounds(cell), p))
				return cell;
		}
		return NOWHERE;
	}

	/** Return the letter of the source word at a point, or -1. */
	getLetterAt(p) {
		return this.game.sourceRow === -1 ? -1 : LETTERS.findIndex(i => contains(this.getLetterBounds(i), p));
	}

	// ---- moving letters ----

	updateCursor(p) {
		const letter = this.getLetterAt(p);
		const hand = this.game.sourceRow === -1 ? this.getCellAt(p) !== NOWHERE
			: this.pickable ? letter !== -1 && this.pickable(letter)
			: (letter !== -1 && this.game.isMovable(letter)) || (this.selected !== -1 && this.isDestination(p));
		this.canvas.style.cursor = hand ? 'pointer' : 'default';
	}

	/** Whether the selected letter can go where a point is. */
	isDestination(p) {
		const target = this.getTargetAt(p);
		return target === NOWHERE ? this.isOnSource(p) : this.game.checkMove(this.selected, target) === Move.ALLOWED;
	}

	isOnSource(p) {
		const cell = this.getCellAt(p);
		return cell !== NOWHERE && getRow(cell) === this.game.sourceRow;
	}

	/** This might turn into a tap or a drag. */
	startPress(p, e) {
		const game = this.game;
		const cell = this.getCellAt(p);
		if (game.sourceRow === -1 && cell !== NOWHERE)
			game.chooseSource(getRow(cell));
		let letter = this.getLetterAt(p);
		if (this.selected === -1 && letter === -1 && cell !== NOWHERE && !game.isStartingWordShown() && getRow(cell) !== game.sourceRow)
			this.onMove(Move.OTHER_SOURCE);
		if (letter !== -1 && !game.isMovable(letter))
			letter = -1;
		if (letter === -1 && this.selected === -1)
			return;
		this.press = { p, letter, clientX: e.clientX, clientY: e.clientY };
		this.paint();
	}

	/** Start dragging the letter that was pressed, if the pointer moved too far for a tap. */
	startDragIfMoved(e) {
		const { p, letter, clientX, clientY } = this.press;
		const slop = e.pointerType === 'mouse' ? MOUSE_SLOP : TOUCH_SLOP;
		if (letter === -1 || Math.hypot(e.clientX - clientX, e.clientY - clientY) <= slop)
			return;
		this.press = null;
		if (this.selected !== -1) {
			this.selected = -1;
			this.onMove(Move.ALLOWED);
		}
		this.startDrag(letter, p);
	}

	/** Select a letter, or move the one that's already selected. If it can't go there, it stays selected. */
	tap({ p, letter }) {
		this.press = null;
		const target = this.getTargetAt(p);
		let move = Move.ALLOWED;
		if (this.selected === -1) {
			this.selected = letter;
		} else if (letter === this.selected) {
			this.cancelMove();
		} else if (target !== NOWHERE) {
			move = this.game.place(this.selected, target);
			if (move === Move.ALLOWED)
				this.cancelMove();
		} else if (letter !== -1) {
			this.selected = letter;
		} else {
			// tapping the starting word takes the letter back, and tapping anything else only deselects it
			if (this.isOnSource(p))
				this.game.remove(this.selected);
			this.cancelMove();
		}
		this.onMove(move);
	}

	startDrag(letter, p) {
		const r = this.getLetterBounds(letter);
		this.dragged = letter;
		// a small tile grows to its full size when it's dragged
		this.offsetX = (p.x - r.x) * TILE / r.size;
		this.offsetY = (p.y - r.y) * TILE / r.size;
		this.moveDrag(p);
	}

	moveDrag(p) {
		this.dragX = p.x - this.offsetX;
		this.dragY = p.y - this.offsetY;
		this.paint();
	}

	/** Return the cell that the center of the dragged letter is over, or NOWHERE. */
	getTarget() {
		return this.getTargetAt({ x: this.dragX + TILE / 2, y: this.dragY + TILE / 2 });
	}

	/** Return the cell at a point that a letter could be put on, or NOWHERE. */
	getTargetAt({ x, y }) {
		// include half of the gap around each tile, so there's nowhere in a word to miss
		const margin = (PITCH - TILE) / 2;
		const column = Math.floor((x - SIDE + margin) / PITCH);
		if (column < 0 || column >= WORD_LENGTH)
			return NOWHERE;
		const row = this.game.getTargetRows().find(r => y >= this.getTop(r) - margin && y < this.getTop(r) - margin + PITCH);
		return row === undefined ? NOWHERE : toCell(row, column);
	}

	/** A letter that's dropped away from the words goes back to where it started. */
	drop() {
		const target = this.getTarget();
		let move = Move.ALLOWED;
		if (target === NOWHERE)
			this.game.remove(this.dragged);
		else
			move = this.game.place(this.dragged, target);
		this.cancelMove();
		this.onMove(move);
	}

	// ---- painting ----

	paint() {
		const game = this.game;
		if (!game || !this.canvas.clientWidth)
			return;
		const g = Theme.prepare(this.canvas);
		const scale = this.canvas.clientWidth / BOARD_WIDTH;
		g.scale(scale, scale);
		for (let row = 0; row < 4; row++) {
			if (row !== game.sourceRow)
				this.paintRow(g, row);
		}
		const solved = game.isSolved() && !game.solutionShown;
		if (solved) {
			// in front of where the source word was, because all of its letters are gone
			g.font = '60px "Changa One"';
			g.textAlign = 'center';
			g.fillStyle = Theme.TEXT;
			g.fillText('Good Job!', BOARD_WIDTH / 2, TOP + TILE / 2 + g.measureText('H').actualBoundingBoxAscent / 2);
		}
		const letters = game.sourceRow === -1 ? [] : LETTERS;
		for (const letter of letters) {
			if (!solved && (game.cells[letter] !== NOWHERE || game.getFoundRow(letter) !== -1 || letter === this.dragged))
				paintOutline(g, this.getSourceBounds(letter), Theme.EMPTY_BORDER, 2);
			if (letter !== this.dragged)
				this.paintLetter(g, letter, this.getLetterBounds(letter));
			if (this.pickable?.(letter) || letter === this.selected)
				paintOutline(g, this.getLetterBounds(letter), Theme.TEXT, 3);
		}
		if (game.sourceRow !== -1 && game.rowWrong[game.sourceRow] && !this.wrongBlinker.isOdd())
			paintCross(g, MARK_X, this.getTop(game.sourceRow) + TILE / 2, MARK);
		if (this.confirmBlinker.isOdd()) {
			g.strokeStyle = RIGHT_COLOR;
			g.lineWidth = 4;
			g.beginPath();
			g.roundRect(SIDE - 2, this.getTop(this.confirmedRow) - 2, WORD_LENGTH * PITCH - 4, TILE + 4, 3);
			g.stroke();
		}
		// these overlap the next word, so they have to be last
		for (const letter of letters) {
			if (letter !== this.dragged && game.letterRight[letter] && !game.rowLocked[getRow(game.cells[letter])]) {
				const r = this.getLetterBounds(letter);
				paintCheckMark(g, r.x + r.size / 2, r.y + r.size + 1, SMALL_MARK);
			}
		}
		if (this.dragged !== -1)
			this.paintDragged(g);
	}

	/** Paint a word without any of the letters on top of it. */
	paintRow(g, row) {
		const game = this.game;
		const color = this.isShownAsWord(row) ? NEW_WORD_COLOR : WORD_TILE;
		for (let column = 0; column < WORD_LENGTH; column++)
			paintTile(g, game.words[row][column], this.getBounds(toCell(row, column)), color);
		if (game.dotsShown)
			this.paintDots(g, row);
		const y = this.getTop(row) + TILE / 2;
		if (game.rowLocked[row])
			paintCheckMark(g, MARK_X, y, MARK);
		else if (game.rowWrong[row] && !this.isLifted(row) && !this.wrongBlinker.isOdd())
			paintCross(g, MARK_X, y, MARK);
	}

	/** Whether to highlight a word that was changed into a real word. It isn't while one of its letters is being dragged. */
	isShownAsWord(row) {
		return !this.isLifted(row) && this.game.isHighlighted(row);
	}

	/** Whether the letter that's being dragged came from a word. */
	isLifted(row) {
		return this.dragged !== -1 && this.game.isOnRow(this.dragged, row);
	}

	/** Paint one dot for each letter that goes on a word, and fill in one for each letter that's there. They match the word's color. */
	paintDots(g, row) {
		const required = this.game.getRequiredCount(row);
		const placed = this.game.getPlacedCount(row) - (this.isLifted(row) ? 1 : 0);
		const spacing = DOT + 6;
		const x = SIDE + WORD_LENGTH * PITCH - (PITCH - TILE) + 16 + DOT / 2;
		const top = this.getTop(row) + TILE / 2 - (required * spacing - 6) / 2 + DOT / 2;
		for (let i = 0; i < required; i++) {
			g.strokeStyle = g.fillStyle = this.isShownAsWord(row) ? NEW_WORD_COLOR : i < placed ? LETTER_COLOR : KEY_COLOR;
			g.lineWidth = 2;
			g.beginPath();
			g.arc(x, top + i * spacing, DOT / 2, 0, 2 * Math.PI);
			g.stroke();
			if (i < placed)
				g.fill();
		}
	}

	paintLetter(g, letter, r) {
		const cell = this.game.cells[letter];
		const newWord = cell !== NOWHERE && letter !== this.dragged && this.isShownAsWord(getRow(cell));
		paintTile(g, this.game.words[this.game.sourceRow][letter], r, newWord ? NEW_WORD_COLOR : LETTER_COLOR);
		// keep showing which letters were added
		if (newWord)
			paintOutline(g, r, LETTER_COLOR, 3);
	}

	paintDragged(g) {
		const target = this.getTarget();
		if (target !== NOWHERE && this.game.checkMove(this.dragged, target) === Move.ALLOWED)
			paintOutline(g, this.getBounds(target), Theme.TEXT, 3);
		g.fillStyle = 'rgb(0 0 0 / 11%)';
		for (let i = 5; i > 0; i--) {
			g.beginPath();
			g.roundRect(this.dragX - i, this.dragY + 4 - i, TILE + 2 * i, TILE + 2 * i, ARC / 2 + i);
			g.fill();
		}
		this.paintLetter(g, this.dragged, { x: this.dragX, y: this.dragY, size: TILE });
	}
}

function contains(r, p) {
	return p.x >= r.x && p.x < r.x + r.size && p.y >= r.y && p.y < r.y + r.size;
}

/** Paint a tile that looks slightly raised. The light comes from the top left. */
function paintTile(g, letter, r, color) {
	const scale = r.size / TILE;
	const bevel = BEVEL * scale;
	const { x, y, size } = r;
	g.save();
	g.beginPath();
	g.roundRect(x, y, size, size, ARC / 2 * scale);
	g.fillStyle = color;
	g.fill();
	g.clip();
	g.fillStyle = 'rgb(255 255 255 / 40%)';
	g.fillRect(x, y, size, bevel);
	g.fillStyle = 'rgb(255 255 255 / 20%)';
	g.fillRect(x, y + bevel, bevel, size - 2 * bevel);
	g.fillStyle = 'rgb(0 0 0 / 25%)';
	g.fillRect(x + size - bevel, y + bevel, bevel, size - 2 * bevel);
	g.fillStyle = 'rgb(0 0 0 / 45%)';
	g.fillRect(x, y + size - bevel, size, bevel);
	g.restore();
	Theme.paintLetter(g, letter.toUpperCase(), x + size / 2, y + size / 2, size * 0.8, color === WORD_TILE ? 'white' : 'black');
}

function paintOutline(g, r, color, width) {
	g.strokeStyle = color;
	g.lineWidth = width;
	g.beginPath();
	g.roundRect(r.x + width / 2, r.y + width / 2, r.size - width, r.size - width, (ARC - width) / 2);
	g.stroke();
}

function paintCheckMark(g, x, y, size) {
	paintMark(g, [[-0.42, 0.02], [-0.12, 0.32], [0.42, -0.32]], x, y, size, RIGHT_COLOR);
}

function paintCross(g, x, y, size) {
	const d = 0.34;
	paintMark(g, [[-d, -d], [d, d], null, [d, -d], [-d, d]], x, y, size, WRONG_COLOR);
}

/** Paint a mark with a dark edge, so it's visible on top of tiles. A null point starts a new line. */
function paintMark(g, points, x, y, size, color) {
	g.beginPath();
	let start = true;
	for (const point of points) {
		if (point)
			g[start ? 'moveTo' : 'lineTo'](x + point[0] * size, y + point[1] * size);
		start = !point;
	}
	g.lineCap = g.lineJoin = 'round';
	g.strokeStyle = Theme.BACKGROUND;
	g.lineWidth = size * 0.2 + 5;
	g.stroke();
	g.strokeStyle = color;
	g.lineWidth = size * 0.2;
	g.stroke();
	g.lineCap = 'butt';
	g.lineJoin = 'miter';
}

/** Confetti that bursts from both bottom corners of a canvas, and then falls. */
class Confetti {
	constructor(canvas) {
		this.canvas = canvas;
		this.pieces = [];
	}

	start() {
		this.stop();
		if (matchMedia('(prefers-reduced-motion: reduce)').matches)
			return;
		this.canvas.hidden = false;
		const width = this.canvas.clientWidth, height = this.canvas.clientHeight;
		const random = (min, max) => min + Math.random() * (max - min);
		for (let i = 0; i < 160; i++) {
			const left = i % 2 === 0;
			this.pieces.push({
				x: left ? 0 : width,
				speedX: width * random(0.02, 0.6) * (left ? 1 : -1),
				// enough speed for the fastest pieces to nearly reach the top
				speedY: -Math.sqrt(2 * Confetti.GRAVITY * height) * random(0.45, 1),
				width: random(7, 12), height: random(5, 9),
				angle: random(0, 2 * Math.PI), spin: random(-6, 6), flip: random(4, 11),
				color: Theme.getRoundColor((i >> 1) % 5),
			});
		}
		this.startTime = performance.now();
		this.frame = requestAnimationFrame(() => this.paint());
	}

	stop() {
		cancelAnimationFrame(this.frame);
		this.pieces = [];
		this.canvas.hidden = true;
	}

	paint() {
		const t = (performance.now() - this.startTime) / 1000;
		if (t >= Confetti.SECONDS) {
			this.stop();
			return;
		}
		const g = Theme.prepare(this.canvas);
		g.globalAlpha = Math.min(1, (Confetti.SECONDS - t) / 0.8);
		for (const piece of this.pieces) {
			g.save();
			g.translate(piece.x + piece.speedX * t, this.canvas.clientHeight + piece.speedY * t + Confetti.GRAVITY * t * t / 2);
			g.rotate(piece.angle + piece.spin * t);
			// squash it, so it looks like it's tumbling
			g.scale(1, Math.max(0.15, Math.abs(Math.cos(piece.flip * t))));
			g.fillStyle = piece.color;
			g.fillRect(-piece.width / 2, -piece.height / 2, piece.width, piece.height);
			g.restore();
		}
		g.globalAlpha = 1;
		this.frame = requestAnimationFrame(() => this.paint());
	}
}
Confetti.SECONDS = 4;
/** In pixels per second, per second. */
Confetti.GRAVITY = 620;
