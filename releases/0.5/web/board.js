'use strict';

/**
 * Paints the rows of tiles and plays the animations. All times are in milliseconds.
 *
 * This never changes the game. The board shows a snapshot of it that is updated by the
 * "play" methods, each of which runs a callback when its animation finishes.
 */
class Board {
	/** How long a new color takes to spread from the middle of a tile to its corners. */
	static SPREAD_TIME = 260;
	static REVEAL_STAGGER = 150;
	/** A tile starts to react to its color just before the color has finished spreading. */
	static REACT_DELAY = 160;
	static REACT_TIME = 340;
	static ROCK_TIME = 360;
	/** How far a tile tilts each way. */
	static ROCK_ANGLE = 15 * Math.PI / 180;
	static SOLVED_STAGGER = 97;
	/** How long a solved word stays still before the rows start to roll away. */
	static SOLVED_PAUSE = 40;
	/** How many rows a rollover discards. */
	static MAX_DISCARD_COUNT = 2;
	static DISCARD_TIME = 420;
	/**
	 * The top row rolls over the top of a wheel, like a paddle on a water mill. These distances
	 * are in tiles. They shrink the row a lot, but it never grows enough to cover the next row.
	 */
	static WHEEL_RADIUS = 3.6;
	/** How far away the viewer is. Smaller numbers exaggerate the perspective. */
	static WHEEL_VIEW_DISTANCE = 1;
	/** How far the viewer's eyes are above the middle of the top row. */
	static WHEEL_EYE_HEIGHT = 0.2;
	/** How far the top edge of the top row rises. There isn't much space above the board. */
	static WHEEL_RISE = 0.1;
	/**
	 * The solved word rolls down a smaller, closer wheel. Its top edge always stays the same
	 * width, so this makes up for that by shrinking the bottom edge more.
	 */
	static DOWN_WHEEL_RADIUS = 1;
	static DOWN_WHEEL_VIEW_DISTANCE = 0.7;
	/** Lets the discarded rows get out of the way before others move into their place. */
	static SLIDE_UP_DELAY = 220;
	static SLIDE_UP_TIME = 600;
	/**
	 * If there are only two guesses, then the second one follows the first over the top of the
	 * wheel. This is just before the first is gone, so the wheel never seems to stop.
	 */
	static SECOND_ROLL_DELAY = 320;
	/** How much longer the empty rows wait for the second guess to get out of the way. */
	static SECOND_ROLL_EXTRA_DELAY = 200;
	static RECOLOR_COLUMN_STAGGER = 60;
	static RECOLOR_ROW_STAGGER = 45;
	static SQUASH_TIME = 450;
	/** How long the highlight takes to slide to another row. */
	static HIGHLIGHT_TIME = 280;
	static STAMP_TIME = 130;
	/** How much larger a letter is when it's first typed; 0 is no zoom. */
	static STAMP_ZOOM = 0.4;
	/** The space on each side of a tile, as a fraction of its cell. */
	static TILE_GAP = 0.06;
	/** How far the rows overshoot when they slide up; 0 is no bounce. */
	static BOUNCE = 2.6;
	/** The outline around the current row is dashed when the row can't be the answer. */
	static IMPOSSIBLE_DASH = [6, 5];
	/** How many tiles wide the board has to be, so there's a little space at each end. */
	static MIN_COLUMNS = 5.5;

	#canvas;
	#game;
	#guesses = [];
	#marks = [];
	#oldMarks = [];
	/** The current word's color. */
	#color;
	#oldColor;
	#typed = '';
	/** What the board proves about each letter in the row being typed. */
	#placements = [];

	/**
	 * What is playing:
	 * - reveal: spread each color across the newest guess. Then correct tiles swell, tiles
	 *   in the wrong place wobble, and tiles that aren't in the word shrink.
	 * - solved: fill the newest guess with color while its tiles rock, because it's correct.
	 * - roll: roll the first guess up over the top, roll the last guess down while it hangs
	 *   from the row above it, slide the other rows up, and bring in empty rows from below.
	 *   If there are only two guesses, then they both roll up over the top, one after the other.
	 * - recolor: spread the new colors over the old colors of every guess.
	 * - squash: squash the row being typed, because it isn't a valid guess.
	 */
	#animation = null;
	#start = 0;
	#elapsed = 0;
	#duration = 0;
	#onFinish = null;
	#framePending = false;
	/** An image of the row that is rolling away. */
	#rowImage = document.createElement('canvas');

	/** The row the highlight is on or sliding to. */
	#highlightRow = 0;
	/** Where the highlight started sliding from, which may be between rows. */
	#highlightFrom = 0;
	#highlightStart = -Infinity;
	/** Whether the clues prove that the letters in the highlighted row aren't the answer. */
	isImpossible = false;
	/** When the last letter was typed. */
	#stampStart = -Infinity;

	constructor(canvas) {
		this.#canvas = canvas;
		new ResizeObserver(() => this.#requestFrame()).observe(canvas);
	}

	setGame(game) {
		this.#animation = null;
		this.#onFinish = null;
		this.#game = game;
		this.#typed = '';
		this.#sync();
		this.#highlightRow = this.#highlightFrom = this.#getCurrentRow();
		this.#highlightStart = -Infinity;
		this.isImpossible = false;
	}

	/** Show the current state of the game. */
	#sync() {
		this.#guesses = [...this.#game.guesses];
		this.#marks = this.#game.marks;
		this.#color = Theme.getRoundColor(this.#game.round);
		this.#requestFrame();
	}

	/** Set the letters in the row being typed. A new letter is stamped onto its tile. */
	setTyped(typed) {
		if (typed.length > this.#typed.length)
			this.#stampStart = performance.now();
		this.#typed = typed;
		const clues = new Clues(this.#game);
		this.#placements = [...typed].map((letter, column) => clues.getPlacement(letter, column));
		this.isImpossible = !clues.canStartWith(typed);
		this.#requestFrame();
	}

	/** Whether an animation is playing that the player has to wait for. */
	get isBusy() {
		return this.#animation !== null && this.#animation !== 'squash';
	}

	/** Reveal the guess that was just added to the game. */
	playReveal(onFinish) {
		this.#typed = '';
		this.#sync();
		this.#play('reveal', Board.REACT_DELAY + Board.REACT_TIME + Board.REVEAL_STAGGER * (WORD_LENGTH - 1), onFinish);
	}

	/** Reveal the guess that was just added to the game, which is correct. */
	playSolved(onFinish) {
		this.#typed = '';
		this.#sync();
		this.#play('solved', Board.ROCK_TIME + Board.SOLVED_STAGGER * (WORD_LENGTH - 1) + Board.SOLVED_PAUSE, onFinish);
	}

	/** Slide the rows. Call this before the game itself rolls over. */
	playRoll(onFinish) {
		this.#play('roll', this.#getSlideUpDelay() + Board.SLIDE_UP_TIME, onFinish);
	}

	/** Recolor the guesses. Call this after the game has rolled over. */
	playRecolor(onFinish) {
		// the board still shows the previous word's colors, including those of the row that
		// was just discarded from the top
		this.#oldMarks = this.#marks.slice(1);
		this.#oldColor = this.#color;
		this.#sync();
		this.#play('recolor', Board.SPREAD_TIME + Board.RECOLOR_COLUMN_STAGGER * (WORD_LENGTH - 1)
			+ Board.RECOLOR_ROW_STAGGER * Math.max(0, this.#guesses.length - 1), onFinish);
	}

	/** Show that the row being typed isn't a valid guess. */
	playSquash() {
		this.#play('squash', Board.SQUASH_TIME, null);
	}

	#play(animation, duration, onFinish) {
		this.#animation = animation;
		this.#duration = duration;
		this.#onFinish = onFinish;
		this.#start = performance.now();
		this.#updateHighlight();
		this.#requestFrame();
	}

	#requestFrame() {
		if (this.#framePending)
			return;
		this.#framePending = true;
		requestAnimationFrame(() => {
			this.#framePending = false;
			this.#tick();
		});
	}

	#tick() {
		if (!this.#game)
			return;
		const now = performance.now();
		this.#elapsed = now - this.#start;
		if (this.#animation && this.#elapsed >= this.#duration) {
			this.#animation = null;
			const callback = this.#onFinish;
			this.#onFinish = null;
			// this may start the next animation
			callback?.();
			this.#updateHighlight();
			this.#elapsed = now - this.#start;
		}
		this.#paint();
		if (this.#animation || this.#getHighlightProgress() < 1 || now - this.#stampStart < Board.STAMP_TIME)
			this.#requestFrame();
	}

	/** The row the player is working on, which is the newest guess until it has been revealed. */
	#getCurrentRow() {
		let row = this.#guesses.length;
		if (this.#animation === 'reveal' || this.#animation === 'solved' || this.#game.status === 'won')
			row--;
		else if (this.#animation === 'roll')
			row -= this.#getDiscardCount();
		return Math.min(row, MAX_ROWS - 1);
	}

	/** The first guess on an empty board might be right, and then it's the only row to discard. */
	#getDiscardCount() {
		return Math.min(Board.MAX_DISCARD_COUNT, this.#guesses.length);
	}

	/** Slide the highlight to the current row, if it isn't already there or on its way. */
	#updateHighlight() {
		const row = this.#getCurrentRow();
		if (row === this.#highlightRow)
			return;
		this.#highlightFrom = this.#getHighlightPosition();
		this.#highlightRow = row;
		// until now this described the guess that was being revealed
		this.isImpossible = !new Clues(this.#game).canStartWith(this.#typed);
		// move along with the other rows
		this.#highlightStart = performance.now() + (this.#animation === 'roll' ? this.#getSlideUpDelay() : 0);
		this.#requestFrame();
	}

	#getHighlightProgress() {
		return clamp((performance.now() - this.#highlightStart) / Board.HIGHLIGHT_TIME);
	}

	#getHighlightPosition() {
		const t = this.#getHighlightProgress();
		return this.#highlightFrom + (this.#highlightRow - this.#highlightFrom) * t * t * (3 - 2 * t);
	}

	/** The progress (from 0 to 1) of a tile whose part of the animation is delayed. */
	#progress(delay, length) {
		return clamp((this.#elapsed - delay) / length);
	}

	/**
	 * Ease from 0 to a distance, going past it before settling. The overshoot is the same
	 * for every distance, so rows that move different distances don't collide.
	 */
	static #easeOutBack(t, distance) {
		const u = t - 1;
		return distance * (1 + u * u * u) + Board.BOUNCE * (u * u * u + u * u);
	}

	#paint() {
		const canvas = this.#canvas;
		const width = canvas.clientWidth, height = canvas.clientHeight;
		if (width === 0 || height === 0)
			return;
		const g = Theme.prepare(canvas);
		/** The size of a tile, including its margin. */
		const pitch = Math.max(1, Math.min((height - 20) / MAX_ROWS, width / Board.MIN_COLUMNS));
		const left = (width - pitch * WORD_LENGTH) / 2, top = (height - pitch * MAX_ROWS) / 2;
		const rowCount = MAX_ROWS + (this.#animation === 'roll' ? this.#getDiscardCount() : 0);
		for (let row = 0; row < rowCount; row++)
			this.#paintRow(g, row, left, top + row * pitch, pitch);
		this.#paintHighlight(g, left, top + this.#getHighlightPosition() * pitch, pitch);
	}

	/** Outline the current row. This goes on top of the tiles, even while it slides past them. */
	#paintHighlight(g, x, y, pitch) {
		g.save();
		g.lineWidth = 1;
		if (this.isImpossible)
			g.setLineDash(Board.IMPOSSIBLE_DASH);
		g.beginPath();
		g.roundRect(x, y, pitch * WORD_LENGTH, pitch, pitch * 0.12);
		if (this.#animation === 'recolor') {
			// fade to the next word's color
			g.strokeStyle = this.#oldColor;
			g.stroke();
			g.globalAlpha = this.#progress(0, Board.SPREAD_TIME);
		}
		g.strokeStyle = this.#color;
		g.stroke();
		g.restore();
	}

	#paintRow(g, row, x, y, pitch) {
		if (this.#animation === 'roll' && (row === 0 || row === this.#guesses.length - 1)) {
			let t = this.#getWheelTurn(0);
			// with only one or two guesses there's no row for the solved word to hang from
			const down = row > 1;
			if (down) {
				// hang from the row above, which is sliding up
				y -= pitch * this.#getSlideDistance(1);
			} else {
				y -= pitch * Board.WHEEL_RISE * t;
				if (row === 1) {
					// follow the bottom edge of the top row, and then roll up after it
					y -= pitch * (1 - new Wheel(t, false).rowHeight);
					t = this.#getWheelTurn(Board.SECOND_ROLL_DELAY);
				}
			}
			this.#paintRowOnWheel(g, row, x, y, pitch, t, down);
			return;
		}
		g.save();
		if (this.#animation === 'roll') {
			// the empty rows also fill the gap left by the solved word
			y -= pitch * this.#getSlideDistance(row < this.#guesses.length ? 1 : this.#getDiscardCount());
			if (row >= MAX_ROWS)
				g.globalAlpha = this.#progress(this.#getSlideUpDelay(), Board.SLIDE_UP_TIME);
		}
		for (let column = 0; column < WORD_LENGTH; column++)
			this.#paintTile(g, row, column, x + column * pitch, y, pitch);
		g.restore();
	}

	/** How far a wheel that starts after a delay has turned, from 0 to 1. */
	#getWheelTurn(delay) {
		return this.#progress(delay, Board.DISCARD_TIME) ** 1.2;
	}

	/** When the rows below the top row start to slide up. */
	#getSlideUpDelay() {
		return Board.SLIDE_UP_DELAY + (this.#guesses.length === 2 ? Board.SECOND_ROLL_EXTRA_DELAY : 0);
	}

	/** How many rows a row has moved up so far, if it's going to move a given number of rows. */
	#getSlideDistance(rows) {
		return Board.#easeOutBack(this.#progress(this.#getSlideUpDelay(), Board.SLIDE_UP_TIME), rows);
	}

	/**
	 * Paint a row that is attached to the front of a wheel, which turns up (or down) and away
	 * from the viewer until the row is edge-on and vanishes. Rolling down is a mirror image of
	 * rolling up, except the edge nearest the viewer (the top) always stays the same width.
	 *
	 * A canvas can't draw in perspective, but every horizontal line in the row stays horizontal.
	 * So this paints the row to an image, and then scales each line of it separately.
	 *
	 * @param y where the top edge of the row appears.
	 * @param t how far the wheel has turned, from 0 to 1.
	 */
	#paintRowOnWheel(g, row, x, y, pitch, t, down) {
		if (t >= 1)
			return;
		const wheel = new Wheel(t, down);

		// work in the screen's pixels, so there are no seams between the lines
		const pixels = g.getTransform().a;
		const image = this.#rowImage;
		image.width = Math.ceil(pitch * WORD_LENGTH * pixels);
		image.height = Math.ceil(pitch * pixels);
		const imageGraphics = image.getContext('2d');
		imageGraphics.scale(pixels, pixels);
		for (let column = 0; column < WORD_LENGTH; column++)
			this.#paintTile(imageGraphics, row, column, column * pitch, 0, pitch);

		const centerX = (x + pitch * WORD_LENGTH / 2) * pixels;
		const topY = y * pixels;
		const unit = pitch * pixels;
		g.save();
		g.resetTransform();
		for (let lineY = Math.floor(topY); lineY < topY + wheel.rowHeight * unit; lineY++) {
			const fromTop = (lineY + 0.5 - topY) / unit;
			const line = wheel.getLine(down ? wheel.nearEdge + fromTop : wheel.farEdge - fromTop);
			if (Math.abs(line) > 0.5)
				continue;
			let scale = wheel.getScale(line);
			if (down)
				// relative to the edge of the tiles nearest the viewer
				scale /= wheel.getScale(Board.TILE_GAP - 0.5);
			const width = image.width * scale;
			const imageY = Math.min(image.height - 1, (down ? 0.5 + line : 0.5 - line) * image.height);
			g.drawImage(image, 0, imageY, image.width, 1, centerX - width / 2, lineY, width, 1);
		}
		g.restore();
	}

	#paintTile(g, row, column, x, y, pitch) {
		const animation = this.#animation;
		const isGuess = row < this.#guesses.length;
		const isNewestGuess = row === this.#guesses.length - 1;
		const isTypedRow = row === this.#guesses.length;
		const letter = (isGuess ? this.#guesses[row] : isTypedRow ? this.#typed : '')[column] ?? '';
		const mark = isGuess ? this.#marks[row][column] : null;
		// the color that's being covered up, and how far the new color has spread
		let oldMark = null;
		let spread = 1;
		let scaleX = 1, scaleY = 1;
		let angle = 0;
		let letterScale = 1;

		if (animation === 'reveal' && isNewestGuess) {
			const delay = column * Board.REVEAL_STAGGER;
			spread = this.#progress(delay, Board.SPREAD_TIME);
			const t = this.#progress(delay + Board.REACT_DELAY, Board.REACT_TIME);
			if (mark === Mark.CORRECT)
				scaleX = scaleY = 1 + 0.18 * Math.sin(t * Math.PI);
			else if (mark === Mark.PRESENT)
				angle = 0.3 * Math.sin(t * Math.PI * 4) * (1 - t);
			else
				scaleX = scaleY = 1 - 0.14 * Math.sin(t * Math.PI);
		} else if (animation === 'recolor' && isGuess) {
			oldMark = this.#oldMarks[row][column];
			spread = this.#progress(row * Board.RECOLOR_ROW_STAGGER + column * Board.RECOLOR_COLUMN_STAGGER, Board.SPREAD_TIME);
		} else if (animation === 'solved' && isNewestGuess) {
			const delay = column * Board.SOLVED_STAGGER;
			spread = this.#progress(delay, Board.SPREAD_TIME);
			// counterclockwise, then clockwise past the middle, then back upright
			angle = -Board.ROCK_ANGLE * Math.sin(this.#progress(delay, Board.ROCK_TIME) * 2 * Math.PI);
		} else if (isTypedRow) {
			if (animation === 'squash') {
				const t = this.#progress(0, Board.SQUASH_TIME);
				const squash = Math.sin(t * Math.PI * 3) * (1 - t);
				scaleX = 1 + 0.1 * squash;
				// barely stretch when it springs back, so it doesn't cover the row above
				scaleY = 1 - (squash > 0 ? 0.55 : 0.12) * squash;
			}
			if (column === this.#typed.length - 1) {
				const t = clamp((performance.now() - this.#stampStart) / Board.STAMP_TIME);
				letterScale = 1 + Board.STAMP_ZOOM * (1 - t) * (1 - t);
			}
		}

		g.save();
		const centerX = x + pitch / 2, centerY = y + pitch / 2;
		g.translate(centerX, centerY);
		g.rotate(angle);
		// a squashed tile stays on the bottom of its cell
		const anchor = animation === 'squash' ? pitch / 2 : 0;
		g.translate(0, anchor);
		g.scale(scaleX, scaleY);
		g.translate(-centerX, -centerY - anchor);

		const gap = pitch * Board.TILE_GAP;
		const tile = { x: x + gap, y: y + gap, size: pitch - 2 * gap, radius: pitch * 0.07 };
		const letterSize = pitch * 0.75 * letterScale;
		if (mark === null || spread < 1) {
			// a new guess looks like it did while it was typed until its colors spread
			const isRevealing = isNewestGuess && (animation === 'reveal' || animation === 'solved');
			const placement = (isRevealing || isTypedRow) && letter ? this.#placements[column] : 'unknown';
			if (placement === 'certain')
				Board.#paintFace(g, tile, Mark.CORRECT, this.#color, letter, letterSize);
			else
				Board.#paintFace(g, tile, oldMark, this.#oldColor, letter, letterSize);
			if (placement === 'impossible')
				Theme.paintDashedOutline(g, tile.x, tile.y, tile.size, tile.radius, this.#color);
		}
		if (mark !== null) {
			if (spread < 1) {
				g.beginPath();
				// far enough to reach the corners
				g.arc(centerX, centerY, pitch * 0.65 * spread, 0, 2 * Math.PI);
				g.clip();
			}
			Board.#paintFace(g, tile, mark, this.#color, letter, letterSize);
		}
		g.restore();
	}

	/**
	 * Paint a tile and its letter.
	 *
	 * @param mark if this is null then the tile is only an outline.
	 */
	static #paintFace(g, { x, y, size, radius }, mark, color, letter, letterSize) {
		if (mark !== null) {
			Theme.paintTile(g, x, y, size, radius, mark, color);
		} else {
			g.strokeStyle = letter ? Theme.TYPED_BORDER : Theme.EMPTY_BORDER;
			g.lineWidth = 1.5;
			g.beginPath();
			g.roundRect(x, y, size, size, radius);
			g.stroke();
		}
		if (letter)
			Theme.paintLetter(g, letter, x + size / 2, y + size / 2, letterSize, Theme.getLetterColor(mark));
	}
}

/**
 * A row that is attached to the front of a wheel, which turns up and away from the viewer until
 * the row is edge-on. All distances are in tiles, and heights are relative to the viewer's eyes.
 * To roll down, turn this upside down.
 */
class Wheel {
	#viewDistance;
	#sin;
	#cos;
	/** The middle of the row. */
	#middleHeight;
	#middleDistance;

	/** @param t how far the wheel has turned, from 0 to 1. */
	constructor(t, down) {
		const radius = down ? Board.DOWN_WHEEL_RADIUS : Board.WHEEL_RADIUS;
		const eye = Board.WHEEL_EYE_HEIGHT;
		this.#viewDistance = down ? Board.DOWN_WHEEL_VIEW_DISTANCE : Board.WHEEL_VIEW_DISTANCE;
		const reach = this.#viewDistance + radius;
		// the angle where the viewer sees the row edge-on
		const maxAngle = Math.acos(radius / Math.hypot(reach, eye)) + Math.atan2(eye, reach);
		this.#sin = Math.sin(maxAngle * t);
		this.#cos = Math.cos(maxAngle * t);
		this.#middleHeight = radius * this.#sin - eye;
		this.#middleDistance = this.#viewDistance + radius * (1 - this.#cos);
		/** Where the edges of the row appear. The near edge starts at the bottom. */
		this.farEdge = (this.#middleHeight + this.#cos / 2) * this.getScale(0.5);
		this.nearEdge = (this.#middleHeight - this.#cos / 2) * this.getScale(-0.5);
	}

	/** How large a line of the row appears, from 0.5 at its far edge to -0.5 at its near edge. */
	getScale(line) {
		return this.#viewDistance / (this.#middleDistance + line * this.#sin);
	}

	/** Which line of the row appears at a height. */
	getLine(height) {
		return (this.#viewDistance * this.#middleHeight - height * this.#middleDistance)
			/ (height * this.#sin - this.#viewDistance * this.#cos);
	}

	/** How tall the row appears. */
	get rowHeight() {
		return this.farEdge - this.nearEdge;
	}
}
