'use strict';

// The words that decorate the opening screen.

/** How many letters can move at once, starting with the best. The others are only used if there's no other way. */
const TRADE_SIZES = [2, 1, 3];

const pickRandom = array => array[Math.floor(Math.random() * array.length)];

/** Return the columns where two words are different. */
const getChanges = (a, b) => LETTERS.filter(i => a[i] !== b[i]);

/** Return every way to spell some letters with different columns of a word. */
function findColumns(word, letters) {
	if (!letters.length)
		return [[]];
	return findColumns(word, letters.slice(0, -1)).flatMap(columns =>
		LETTERS.filter(i => word[i] === letters.at(-1) && !columns.includes(i)).map(i => [...columns, i]));
}

/**
 * Return a random way for one word to give 1 to 3 letters to another, or null if there isn't one.
 * This turns both of them into new words: the letters cover some of the target's, and there are
 * different letters under the ones that leave the source.
 *
 * @param used the words that can't be made.
 */
function findTrade(words, used) {
	const answers = ANSWERS.filter(word => !used.has(word));
	/** For each word, what it can turn into, grouped by which columns change. */
	const changes = words.map(word => {
		const map = new Map();
		for (const answer of answers) {
			const columns = getChanges(word, answer);
			if (columns.length > Math.max(...TRADE_SIZES))
				continue;
			const key = columns.join('');
			if (!map.has(key))
				map.set(key, []);
			map.get(key).push(answer);
		}
		return map;
	});

	const trades = [];
	changes.forEach((map, target) => {
		for (const newTarget of [...map.values()].flat()) {
			const to = getChanges(words[target], newTarget);
			words.forEach((word, source) => {
				if (source === target)
					return;
				for (const from of findColumns(word, to.map(i => newTarget[i]))) {
					const newSources = changes[source].get([...from].sort().join(''))?.filter(w => w !== newTarget);
					if (newSources?.length)
						trades.push({ source, target, from, to, newSources, newTarget });
				}
			});
		}
	});
	if (!trades.length)
		return null;
	const count = TRADE_SIZES.find(size => trades.some(trade => trade.to.length === size));
	const { newSources, ...trade } = pickRandom(trades.filter(trade => trade.to.length === count));
	return { ...trade, newSource: pickRandom(newSources) };
}

/** Three rows of words that trade letters to make new words. */
class WordBox {
	static ROW_COUNT = 3;
	/** The gap between tiles, relative to a tile. */
	static GAP = 0.12;
	/** How much bigger tiles get when they pulse or move. */
	static GROWTH = 0.13;
	static PULSE_COUNT = 2;
	/** How thick the border around a tile that's about to be covered is, relative to a tile. */
	static BORDER = 0.08;
	static BORDER_OPACITY = 0.3;
	/** The tiles are dim so they don't compete with the controls. This is the same as Rollover's background. */
	static OPACITY = 0.4;
	/** In seconds. */
	static MIN_REST = 1.4;
	static MAX_REST = 2.6;
	static PULSE_TIME = 1.1;
	static SLIDE_TIME = 0.75;
	/** The time between one letter leaving and the next. */
	static SLIDE_DELAY = 0.12;
	static REPLACE_TIME = 1.4;

	/** Each row is an array of tiles, which have a letter and a color. */
	#rows = WordBox.#createRows();
	/** The rows that are sliding away. */
	#oldRows = null;
	/** Every word since the last time the rows were replaced, so words don't change back. */
	#used = new Set(this.#getWords());
	#trade = null;
	/** The tiles that are changing words. */
	#moving = [];
	/** What happens now, and what comes after it. */
	#phase;
	#elapsed = 0;
	#duration = 0;

	constructor() {
		this.#rest();
		// so the two strips don't move at the same time
		this.#elapsed = (Math.random() * 2 - 1) * WordBox.MIN_REST;
	}

	/** Every row starts with its own color. */
	static #createRows() {
		const colors = [...Theme.ROUND_COLORS], answers = [...ANSWERS];
		const take = array => array.splice(Math.floor(Math.random() * array.length), 1)[0];
		return Array.from({ length: WordBox.ROW_COUNT }, () => {
			const color = take(colors);
			return [...take(answers)].map(letter => ({ letter, color }));
		});
	}

	#getWords() {
		return this.#rows.map(row => row.map(tile => tile.letter).join(''));
	}

	/** Return whether this has to be painted again. */
	advance(seconds) {
		this.#elapsed += seconds;
		const finished = this.#elapsed >= this.#duration;
		if (finished)
			this.#phase.next();
		// nothing changes during a rest
		return finished || !this.isResting();
	}

	/** Whether this is between animations. */
	isResting() {
		return this.#phase.name === 'rest';
	}

	// ---- phases ----

	#setPhase(name, duration, next) {
		this.#phase = { name, next };
		this.#duration = duration;
		this.#elapsed = 0;
	}

	#rest() {
		const { MIN_REST, MAX_REST } = WordBox;
		this.#setPhase('rest', MIN_REST + Math.random() * (MAX_REST - MIN_REST), () => {
			this.#trade = findTrade(this.#getWords(), this.#used);
			if (this.#trade)
				this.#pulse();
			else
				this.#replaceRows();
		});
	}

	/** Show which letters are about to move. */
	#pulse() {
		const { source, target, from, to } = this.#trade;
		this.#moving = from.map((column, i) => ({ tile: this.#rows[source][column], source, target, from: column, to: to[i] }));
		this.#setPhase('pulse', WordBox.PULSE_TIME, () => this.#slide());
	}

	/** Move the letters. The ones under them were there all along, as far as anyone can tell. */
	#slide() {
		const { source, from, newSource } = this.#trade;
		for (const column of from) {
			const color = pickRandom(Theme.ROUND_COLORS.filter(c => c !== this.#rows[source][column].color));
			this.#rows[source][column] = { letter: newSource[column], color };
		}
		const { SLIDE_TIME, SLIDE_DELAY } = WordBox;
		this.#setPhase('slide', SLIDE_TIME + (from.length - 1) * SLIDE_DELAY, () => this.#land());
	}

	#land() {
		for (const { tile, target, to } of this.#moving)
			this.#rows[target][to] = tile;
		this.#moving = [];
		for (const word of this.#getWords())
			this.#used.add(word);
		this.#rest();
	}

	/** Slide in new words, because the old ones can't trade any more letters. */
	#replaceRows() {
		this.#oldRows = this.#rows;
		this.#rows = WordBox.#createRows();
		this.#used = new Set(this.#getWords());
		this.#setPhase('replace', WordBox.REPLACE_TIME, () => {
			this.#oldRows = null;
			this.#rest();
		});
	}

	// ---- painting ----

	/** Return the length of several tiles and the gaps between them, relative to a tile. */
	static getLength(count) {
		return count + (count - 1) * WordBox.GAP;
	}

	/**
	 * @param size the size of a tile.
	 * @param fade how far past the box rows are when they've faded away.
	 * @param region everything that this can paint, which doesn't overlap any other box's region.
	 */
	paint(g, { left, top, size, fade, region }) {
		const pitch = size * (1 + WordBox.GAP);
		const getBounds = (row, column) => ({ x: left + column * pitch, y: top + row * pitch, size });
		const paintRows = (rows, offset) => rows.forEach((row, i) => row.forEach((tile, column) => {
			const r = getBounds(i, column);
			// the middle row goes the other way
			r.x += i % 2 === 0 ? offset : -offset;
			const outside = Math.max(left - r.x, r.x - getBounds(i, WORD_LENGTH - 1).x);
			g.globalAlpha = clamp(1 - outside / fade);
			paintTile(g, tile.letter, r, tile.color);
			g.globalAlpha = 1;
		}));
		if (this.#oldRows) {
			const t = ease(this.#elapsed / this.#duration);
			const distance = size * (WordBox.getLength(WORD_LENGTH) + 1);
			paintRows(this.#oldRows, distance * t);
			paintRows(this.#rows, distance * (t - 1));
		} else {
			paintRows(this.#rows, 0);
		}
		// the last letter leaves last, so it's under the others
		for (let i = this.#moving.length - 1; i >= 0; i--)
			this.#paintMoving(g, this.#moving[i], i, getBounds);
		// dim the tiles by covering them with the background, because tiles that overlap can't be transparent
		g.globalAlpha = 1 - WordBox.OPACITY;
		g.fillStyle = Theme.BACKGROUND;
		g.fillRect(region.x, region.y, region.width, region.height);
		g.globalAlpha = 1;
		if (this.#phase.name === 'pulse')
			this.#paintReplaced(g, getBounds);
	}

	/** How far along the pulse is, from 0 to 1. Everything that pulses does it together. */
	#getPulse() {
		return Math.sin(clamp(this.#elapsed / this.#duration) * WordBox.PULSE_COUNT * Math.PI) ** 2;
	}

	/** Blink a border around the tiles that are about to be covered. */
	#paintReplaced(g, getBounds) {
		g.globalAlpha = WordBox.BORDER_OPACITY * this.#getPulse();
		for (const { target, to } of this.#moving) {
			const { x, y, size } = getBounds(target, to);
			const width = size * WordBox.BORDER;
			// halfway into the gap between tiles
			paintOutline(g, { x: x - width / 2, y: y - width / 2, size: size + width }, Theme.TEXT, width);
		}
		g.globalAlpha = 1;
	}

	/** Paint a letter that's about to move, or that's between two words. */
	#paintMoving(g, { tile, source, target, from, to }, index, getBounds) {
		const { GROWTH, SLIDE_DELAY, SLIDE_TIME } = WordBox;
		const start = getBounds(source, from), end = getBounds(target, to);
		let t = 0, lift;
		if (this.#phase.name === 'pulse') {
			lift = this.#getPulse();
		} else {
			t = ease((this.#elapsed - index * SLIDE_DELAY) / SLIDE_TIME);
			lift = Math.sin(t * Math.PI);
		}
		const size = start.size * (1 + GROWTH * lift);
		const grown = (size - start.size) / 2;
		const r = { x: start.x + (end.x - start.x) * t - grown, y: start.y + (end.y - start.y) * t - grown, size };
		if (lift > 0) {
			g.save();
			g.shadowColor = `rgb(0 0 0 / ${60 * lift}%)`;
			g.shadowBlur = size * 0.2 * (window.devicePixelRatio || 1);
			g.fillStyle = tile.color;
			g.beginPath();
			g.roundRect(r.x, r.y, size, size, size * 0.07);
			g.fill();
			g.restore();
		}
		paintTile(g, tile.letter, r, tile.color);
	}
}

/**
 * Decorates the opening screen with strips of boxes of words. There's one below the controls, and
 * another one above them if the window is big. The CSS decides which: the canvas is behind the
 * controls if the window is big, or below them if it's small.
 *
 * The boxes in a strip take turns, from left to right, so only one of them moves at a time.
 */
class TradingWords {
	/** The size of the tiles, which is the same as Rollover's background. */
	static TILE_SIZE = 36;
	/** The smallest space between the boxes in a strip. */
	static MIN_BOX_GAP = 56;
	/** The smallest space above and below a strip. */
	static STRIP_MARGIN = 12;

	#canvas;
	#firstControl;
	#lastControl;
	/** Each strip has its boxes, the layout of each box, and the index of the box whose turn it is. */
	#strips = [];
	#frame = 0;
	#last = 0;
	/** Some people ask their computer for less motion, and then the words stay still. */
	#reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');

	/** @param firstControl the element at the top of the controls, and lastControl is the one at the bottom. */
	constructor(canvas, firstControl, lastControl) {
		this.#canvas = canvas;
		this.#firstControl = firstControl;
		this.#lastControl = lastControl;
		new ResizeObserver(() => this.#resize()).observe(canvas);
	}

	/** Start moving, or continue from where this stopped. */
	start() {
		this.stop();
		this.#last = performance.now();
		this.#resize();
		this.#frame = requestAnimationFrame(() => this.#tick());
	}

	stop() {
		cancelAnimationFrame(this.#frame);
	}

	#tick() {
		const now = performance.now();
		// don't jump ahead after a pause, such as when the page was in the background
		const seconds = Math.min(0.1, (now - this.#last) / 1000);
		this.#last = now;
		if (!this.#reducedMotion.matches) {
			for (const strip of this.#strips)
				this.#advance(strip, seconds);
		}
		this.#frame = requestAnimationFrame(() => this.#tick());
	}

	/** Move the box whose turn it is. Once its animation is finished, it's the next one's turn. */
	#advance(strip, seconds) {
		const box = strip.boxes[strip.turn], layout = strip.layouts[strip.turn];
		if (!box.advance(seconds))
			return;
		// repaint this box without the others
		const g = this.#canvas.getContext('2d');
		const { x, y, width, height } = layout.region;
		g.fillStyle = Theme.BACKGROUND;
		g.fillRect(x, y, width, height);
		box.paint(g, layout);
		if (box.isResting())
			strip.turn = (strip.turn + 1) % strip.boxes.length;
	}

	#resize() {
		const width = this.#canvas.clientWidth, height = this.#canvas.clientHeight;
		if (!width)
			return;
		// keep the boxes that still fit
		this.#strips = this.#createLayouts(width, height).map((layouts, i) => {
			const { boxes = [], turn = 0 } = this.#strips[i] ?? {};
			return {
				layouts,
				boxes: layouts.map((layout, j) => boxes[j] ?? new WordBox()),
				turn: turn < layouts.length ? turn : 0,
			};
		});
		this.#paint();
	}

	/** Return the layouts of as many boxes as fit in each strip. The bottom strip is first, because it's always there. */
	#createLayouts(width, height) {
		const { TILE_SIZE, MIN_BOX_GAP, STRIP_MARGIN } = TradingWords;
		// the top and bottom of the space for each strip
		let spaces = [[0, height]];
		if (getComputedStyle(this.#canvas).position === 'absolute') {
			const canvasTop = this.#canvas.getBoundingClientRect().top;
			spaces = [[this.#lastControl.getBoundingClientRect().bottom - canvasTop, height],
				[0, this.#firstControl.getBoundingClientRect().top - canvasTop]];
		}
		const columns = WordBox.getLength(WORD_LENGTH), rows = WordBox.getLength(WordBox.ROW_COUNT);
		// the tiles are only smaller if the window is short
		const size = Math.min(TILE_SIZE, ...spaces.map(([top, bottom]) => (bottom - top - 2 * STRIP_MARGIN) / rows));
		const boxWidth = size * columns;
		const count = Math.max(1, Math.floor((width - MIN_BOX_GAP) / (boxWidth + MIN_BOX_GAP)));
		const gap = (width - count * boxWidth) / (count + 1);
		// don't let boxes that are next to each other overlap
		const fade = Math.min(size, gap / 2);
		return spaces.map(([spaceTop, spaceBottom]) => Array.from({ length: count }, (_, i) => {
			const left = gap + i * (boxWidth + gap), top = (spaceTop + spaceBottom - size * rows) / 2;
			return {
				left,
				top,
				size,
				fade,
				region: {
					x: left - fade,
					y: top - STRIP_MARGIN,
					width: boxWidth + 2 * fade,
					height: size * rows + 2 * STRIP_MARGIN,
				},
			};
		}));
	}

	#paint() {
		const g = Theme.prepare(this.#canvas);
		// this can't be transparent, or else painting boxes again leaves faint lines at their edges
		g.fillStyle = Theme.BACKGROUND;
		g.fillRect(0, 0, this.#canvas.clientWidth, this.#canvas.clientHeight);
		for (const { boxes, layouts } of this.#strips)
			boxes.forEach((box, i) => box.paint(g, layouts[i]));
	}
}

/** Speed up at the start and slow down at the end. */
function ease(value) {
	const t = clamp(value);
	return t * t * (3 - 2 * t);
}
