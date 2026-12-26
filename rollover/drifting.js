'use strict';

/**
 * A slanted background of random words. Every other row drifts to the right, and the rows
 * between them drift to the left.
 */
class DriftingWords {
	static ANGLE = -10 * Math.PI / 180;
	static OPACITY = 0.4;
	static TILE_SIZE = 36;
	static TILE_PITCH = 40;
	static WORD_WIDTH = WORD_LENGTH * 40 - 4;
	/** The distance from the start of one word to the start of the next. */
	static WORD_PITCH = DriftingWords.WORD_WIDTH + 26;
	static ROW_PITCH = 50;
	/** In pixels per second. */
	static MIN_SPEED = 16;
	static MAX_SPEED = 30;

	#canvas;
	#rows = [];
	#frame = 0;
	#last = 0;
	/** Some people ask their computer for less motion, and then the words stay still. */
	#reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');

	constructor(canvas) {
		this.#canvas = canvas;
		addEventListener('resize', () => {
			if (this.#frame)
				this.#paint();
		});
	}

	start() {
		this.stop();
		this.#canvas.hidden = false;
		this.#last = performance.now();
		this.#tick();
	}

	stop() {
		cancelAnimationFrame(this.#frame);
		this.#frame = 0;
		this.#canvas.hidden = true;
	}

	#tick() {
		const now = performance.now();
		// don't jump ahead after a pause, such as when the page was in the background
		const seconds = Math.min(0.1, (now - this.#last) / 1000);
		this.#last = now;
		if (!this.#reducedMotion.matches)
			this.#rows.forEach(row => row.x += row.velocity * seconds);
		this.#paint();
		this.#frame = requestAnimationFrame(() => this.#tick());
	}

	/** Words are painted in advance. A word isn't the same color as the word it's next to. */
	static #createWord(neighbor) {
		const color = pickRandom(Theme.ROUND_COLORS.filter(color => color !== neighbor?.color));
		const size = DriftingWords.TILE_SIZE;
		const image = document.createElement('canvas');
		image.width = DriftingWords.WORD_WIDTH * 2;
		image.height = size * 2;
		const g = image.getContext('2d');
		g.scale(2, 2);
		[...pickRandom(ANSWERS)].forEach((letter, i) => {
			const x = i * DriftingWords.TILE_PITCH;
			Theme.paintTile(g, x, 0, size, 3, Mark.CORRECT, color);
			Theme.paintLetter(g, letter, x + size / 2, size / 2, size * 0.8, 'black');
		});
		return { color, image };
	}

	/** Add and remove words so they cover a width. */
	static #fill(row, width) {
		const pitch = DriftingWords.WORD_PITCH;
		const { words } = row;
		while (row.x > 0) {
			words.unshift(DriftingWords.#createWord(words[0]));
			row.x -= pitch;
		}
		while (row.x < -pitch && words.length > 0) {
			words.shift();
			row.x += pitch;
		}
		while (row.x + words.length * pitch < width)
			words.push(DriftingWords.#createWord(words.at(-1)));
		while (row.x + (words.length - 1) * pitch > width)
			words.pop();
	}

	#paint() {
		const { ANGLE, ROW_PITCH, WORD_PITCH, WORD_WIDTH, TILE_SIZE, MIN_SPEED, MAX_SPEED } = DriftingWords;
		const g = Theme.prepare(this.#canvas);
		const width = this.#canvas.clientWidth, height = this.#canvas.clientHeight;
		// how much of the slanted rows it takes to cover the corners
		const sin = Math.abs(Math.sin(ANGLE)), cos = Math.cos(ANGLE);
		const rowWidth = width * cos + height * sin;
		const rowCount = Math.ceil((width * sin + height * cos) / ROW_PITCH);
		while (this.#rows.length < rowCount) {
			const speed = MIN_SPEED + Math.random() * (MAX_SPEED - MIN_SPEED);
			this.#rows.push({
				words: [],
				velocity: this.#rows.length % 2 === 0 ? speed : -speed,
				x: -Math.random() * WORD_PITCH,
			});
		}
		g.globalAlpha = DriftingWords.OPACITY;
		g.translate(width / 2, height / 2);
		g.rotate(ANGLE);
		g.translate(-rowWidth / 2, -rowCount * ROW_PITCH / 2);
		this.#rows.slice(0, rowCount).forEach((row, i) => {
			DriftingWords.#fill(row, rowWidth);
			row.words.forEach((word, j) =>
				g.drawImage(word.image, row.x + j * WORD_PITCH, i * ROW_PITCH, WORD_WIDTH, TILE_SIZE));
		});
	}
}

/** A pie chart of how many words are solved, with one wedge in the color of each round. */
class ProgressPie {
	static ANIMATION_TIME = 700;

	#canvas;
	#solvedCount = 0;
	/** The number of words the pie currently shows, which catches up to the solved count. */
	#shownCount = 0;
	#from = 0;
	#start = 0;
	#frame = 0;

	constructor(canvas) {
		this.#canvas = canvas;
	}

	/** @param animate whether the pie sweeps to its new value or jumps to it. */
	setSolvedCount(count, animate) {
		if (animate && count === this.#solvedCount)
			return;
		this.#solvedCount = count;
		this.#from = animate ? this.#shownCount : count;
		this.#start = performance.now();
		this.#tick();
	}

	#tick() {
		cancelAnimationFrame(this.#frame);
		const t = clamp((performance.now() - this.#start) / ProgressPie.ANIMATION_TIME);
		// ease in and out
		this.#shownCount = this.#from + (this.#solvedCount - this.#from) * t * t * (3 - 2 * t);
		this.#paint();
		if (t < 1)
			this.#frame = requestAnimationFrame(() => this.#tick());
	}

	#paint() {
		const g = Theme.prepare(this.#canvas);
		const center = this.#canvas.clientWidth / 2;
		const wedge = 2 * Math.PI / WORD_COUNT;
		const fill = (color, start, angle) => {
			g.fillStyle = color;
			g.beginPath();
			g.moveTo(center, center);
			g.arc(center, center, Math.max(0, center - 1), start, start + angle);
			g.fill();
		};
		fill(Theme.EMPTY_BORDER, 0, 2 * Math.PI);
		// one wedge per word, clockwise from the top
		for (let i = 0; i < this.#shownCount; i++)
			fill(Theme.getRoundColor(i), -Math.PI / 2 + i * wedge, wedge * Math.min(1, this.#shownCount - i));
	}
}
