'use strict';

// Colors and painting shared by everything that is drawn on a canvas.

const Theme = {
	BACKGROUND: '#121213',
	TEXT: '#FFFFFF',
	EMPTY_BORDER: '#3A3A3C',
	TYPED_BORDER: '#7A7A7D',
	/** The background of letters that aren't in the word. */
	ABSENT: '#3A3A3C',
	/** The colors that the rounds of a game cycle through. They all contrast best with black. */
	ROUND_COLORS: ['#FFB5B5', '#FFDD55', '#00CCFF', '#66D166', '#B899FF'],
	/** How thick the frame around a partially correct letter is. */
	FRAME_WIDTH: 3,
	DASHED_WIDTH: 2,
	DASH_LENGTH: 6,

	/** Return the color for letters that are in the word. The first round is 0. */
	getRoundColor(round) {
		return Theme.ROUND_COLORS[(round + 1) % Theme.ROUND_COLORS.length];
	},

	getLetterColor(mark) {
		return mark === Mark.CORRECT ? 'black' : Theme.TEXT;
	},

	/**
	 * Paint a tile: filled with its color if the letter is correct, framed with it if the
	 * letter is in the wrong place, or gray if it's absent.
	 */
	paintTile(g, x, y, size, radius, mark, color) {
		g.fillStyle = mark === Mark.CORRECT ? color : mark === Mark.PRESENT ? Theme.BACKGROUND : Theme.ABSENT;
		g.beginPath();
		g.roundRect(x, y, size, size, radius);
		g.fill();
		if (mark === Mark.PRESENT) {
			const w = Theme.FRAME_WIDTH;
			g.fillStyle = color;
			g.roundRect(x + w, y + w, size - 2 * w, size - 2 * w, Math.max(0, radius - w));
			g.fill('evenodd');
		}
	},

	/** Paint a dashed outline in a tile whose letter can't be correct. */
	paintDashedOutline(g, x, y, size, radius, color) {
		const w = Theme.DASHED_WIDTH;
		const length = size - w;
		const arc = Math.max(0, radius - w / 2);
		// adjust the dashes so a whole number of them fit
		const perimeter = 4 * length - (8 - 2 * Math.PI) * arc;
		const dash = perimeter / (2 * Math.round(perimeter / (2 * Theme.DASH_LENGTH)));
		g.save();
		g.strokeStyle = color;
		g.lineWidth = w;
		g.setLineDash([dash, dash]);
		g.beginPath();
		g.roundRect(x + w / 2, y + w / 2, length, length, arc);
		g.stroke();
		g.restore();
	},

	/** Paint a letter in the middle of a tile. */
	paintLetter(g, letter, centerX, centerY, size, color) {
		g.font = `700 ${size}px Blinker`;
		g.textAlign = 'center';
		g.fillStyle = color;
		// center the capitals, because fonts can include a lot of empty space above them
		g.fillText(letter, centerX, centerY + g.measureText('H').actualBoundingBoxAscent / 2);
	},

	/** Make a canvas as sharp as the screen, and return a context that uses CSS pixels. */
	prepare(canvas) {
		const scale = window.devicePixelRatio || 1;
		const width = Math.round(canvas.clientWidth * scale), height = Math.round(canvas.clientHeight * scale);
		if (canvas.width !== width || canvas.height !== height) {
			canvas.width = width;
			canvas.height = height;
		}
		const g = canvas.getContext('2d');
		g.setTransform(scale, 0, 0, scale, 0, 0);
		g.clearRect(0, 0, canvas.clientWidth, canvas.clientHeight);
		return g;
	},
};

function clamp(value) {
	return Math.min(1, Math.max(0, value));
}
