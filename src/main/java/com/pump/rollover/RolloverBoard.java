package com.pump.rollover;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.List;
import java.util.stream.IntStream;

import javax.swing.JComponent;
import javax.swing.Timer;

import com.pump.rollover.Clues.Placement;

/**
 * Paints the rows of tiles and plays the animations.
 * <p>
 * This never changes the game. The board shows a snapshot of it that is updated
 * by {@link #sync()} and by the "play" methods, each of which runs a callback
 * when its animation finishes.
 */
class RolloverBoard extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int COLUMNS = RolloverGame.WORD_LENGTH;

	/** How long a new color takes to spread from the middle of a tile to its corners. */
	private static final int SPREAD_MILLIS = 260;
	private static final int REVEAL_STAGGER = 150;
	/** A tile starts to react to its color just before the color has finished spreading. */
	private static final int REACT_DELAY = 160;
	private static final int REACT_MILLIS = 340;
	private static final int ROCK_MILLIS = 360;
	/** How far a tile tilts each way. */
	private static final double ROCK_DEGREES = 15;
	private static final int SOLVED_STAGGER = 97;
	/** How long a solved word stays still before the rows start to roll away. */
	private static final int SOLVED_PAUSE = 40;
	/** How many rows a rollover discards. */
	private static final int DISCARD_COUNT = 2;
	private static final int DISCARD_MILLIS = 420;
	/**
	 * The top row rolls over the top of a wheel, like a paddle on a water mill. These
	 * distances are in tiles. They shrink the row a lot, but it never grows enough to
	 * cover the next row.
	 */
	private static final double WHEEL_RADIUS = 3.6;
	/** How far away the viewer is. Smaller numbers exaggerate the perspective. */
	private static final double WHEEL_VIEW_DISTANCE = 1;
	/** How far the viewer's eyes are above the middle of the top row. */
	private static final double WHEEL_EYE_HEIGHT = 0.2;
	/** How far the top edge of the top row rises. There isn't much space above the board. */
	private static final double WHEEL_RISE = 0.1;
	/**
	 * The solved word rolls down a smaller, closer wheel. Its top edge always stays the
	 * same width, so this makes up for that by shrinking the bottom edge more.
	 */
	private static final double DOWN_WHEEL_RADIUS = 1;
	private static final double DOWN_WHEEL_VIEW_DISTANCE = 0.7;
	/** Lets the discarded rows get out of the way before others move into their place. */
	private static final int SLIDE_UP_DELAY = 220;
	private static final int SLIDE_UP_MILLIS = 600;
	/**
	 * If there are only two guesses, then the second one follows the first over the top
	 * of the wheel. This is just before the first is gone, so the wheel never seems to stop.
	 */
	private static final int SECOND_ROLL_DELAY = 320;
	/** How much longer the empty rows wait for the second guess to get out of the way. */
	private static final int SECOND_ROLL_EXTRA_DELAY = 200;
	private static final int RECOLOR_COLUMN_STAGGER = 60;
	private static final int RECOLOR_ROW_STAGGER = 45;
	private static final int SQUASH_MILLIS = 450;
	/** How long the highlight takes to slide to another row. */
	private static final int HIGHLIGHT_MILLIS = 280;
	/** The thickness of the outline around the current row. */
	private static final int HIGHLIGHT_WIDTH = 1;
	private static final Stroke HIGHLIGHT_STROKE = new BasicStroke(HIGHLIGHT_WIDTH);
	/** The outline when the row can't be the answer. */
	private static final Stroke IMPOSSIBLE_STROKE = new BasicStroke(HIGHLIGHT_WIDTH, BasicStroke.CAP_BUTT,
			BasicStroke.JOIN_ROUND, 1, new float[] { 6, 5 }, 0);
	private static final int STAMP_MILLIS = 130;
	/** How much larger a letter is when it's first typed; 0 is no zoom. */
	private static final double STAMP_ZOOM = 0.4;

	/** The space on each side of a tile, as a fraction of its cell. */
	private static final double TILE_GAP = 0.06;

	/** How far the rows overshoot when they slide up; 0 is no bounce. */
	private static final double BOUNCE = 2.6;

	private enum Animation {
		/**
		 * Spread each color across the newest guess. Then correct tiles swell, tiles
		 * in the wrong place wobble, and tiles that aren't in the word shrink.
		 */
		REVEAL,
		/** Fill the newest guess with color while its tiles rock, because it's correct. */
		SOLVED,
		/**
		 * Roll the first guess up over the top, roll the last guess down while it hangs
		 * from the row above it, slide the other rows up, and bring in empty rows from
		 * below to replace the discarded ones. If there are only two guesses, then they
		 * both roll up over the top, one after the other.
		 */
		ROLL,
		/** Spread the new colors over the old colors of every guess. */
		RECOLOR,
		/** Squash the row being typed, because it isn't a valid guess. */
		SQUASH
	}

	private RolloverGame game;
	private List<String> guesses = List.of();
	private List<Mark[]> marks = List.of();
	private List<Mark[]> oldMarks = List.of();
	/** The current word's color, for letters that are in the word. */
	private Color color;
	private Color oldColor;
	private String typed = "";
	/** What the board proves about each letter in the row being typed. */
	private List<Placement> placements = List.of();

	private Animation animation;
	private long startNanos;
	private double elapsed;
	private int duration;
	private Runnable onFinish;
	private final Timer timer = new Timer(12, e -> tick());

	/** The row the highlight is on or sliding to. */
	private int highlightRow;
	/** Whether the clues prove that the letters in the highlighted row aren't the answer. */
	private boolean impossible;
	/** Where the highlight started sliding from, which may be between rows. */
	private double highlightStart;
	private long highlightNanos;
	private final Timer highlightTimer = new Timer(12, e -> slideHighlight());

	/** When the last letter was typed. */
	private long stampNanos;
	private final Timer stampTimer = new Timer(12, e -> stamp());

	RolloverBoard() {
		setPreferredSize(new Dimension(440, 300));
		setMinimumSize(new Dimension(260, 200));
	}

	void setGame(RolloverGame game) {
		timer.stop();
		animation = null;
		onFinish = null;
		this.game = game;
		typed = "";
		sync();
		highlightTimer.stop();
		highlightRow = getCurrentRow();
		impossible = false;
		highlightStart = highlightRow;
	}

	/** Show the current state of the game, without animating. */
	void sync() {
		guesses = List.copyOf(game.getGuesses());
		marks = game.getMarks();
		color = Theme.getRoundColor(game.getRound());
		repaint();
	}

	/** Set the letters in the row being typed. A new letter is stamped onto its tile. */
	void setTyped(String typed) {
		if (typed.length() > this.typed.length()) {
			stampNanos = System.nanoTime();
			stampTimer.start();
		}
		this.typed = typed;
		Clues clues = new Clues(game.getGuesses(), game.getWord());
		placements = IntStream.range(0, typed.length())
				.mapToObj(column -> clues.getPlacement(typed.charAt(column), column)).toList();
		impossible = !clues.canStartWith(typed);
		repaint();
	}

	private void stamp() {
		if (System.nanoTime() - stampNanos > STAMP_MILLIS * 1_000_000L)
			stampTimer.stop();
		repaint();
	}

	/** Return the row the player is working on, which is the newest guess until it has been revealed. */
	private int getCurrentRow() {
		int row = guesses.size();
		if (animation == Animation.REVEAL || animation == Animation.SOLVED
				|| game.getStatus() == RolloverGame.Status.WON)
			row--;
		else if (animation == Animation.ROLL)
			row -= getDiscardCount();
		return Math.min(row, RolloverGame.MAX_ROWS - 1);
	}

	/** Return how many rows roll away. The first guess on an empty board might be right, and then it's the only row. */
	private int getDiscardCount() {
		return Math.min(DISCARD_COUNT, guesses.size());
	}

	/** Slide the highlight to the current row, if it isn't already there or on its way. */
	private void updateHighlight() {
		int row = getCurrentRow();
		if (row == highlightRow)
			return;
		highlightStart = getHighlightPosition();
		highlightRow = row;
		// until now this described the guess that was being revealed
		impossible = !new Clues(game.getGuesses(), game.getWord()).canStartWith(typed);
		highlightNanos = System.nanoTime();
		if (animation == Animation.ROLL)
			// move along with the other rows
			highlightNanos += getSlideUpDelay() * 1_000_000L;
		highlightTimer.start();
	}

	private void slideHighlight() {
		if (getHighlightProgress() >= 1)
			highlightTimer.stop();
		repaint();
	}

	private double getHighlightProgress() {
		return Math.clamp((System.nanoTime() - highlightNanos) / 1_000_000.0 / HIGHLIGHT_MILLIS, 0.0, 1.0);
	}

	/** Return the row the highlight is on right now, which may be between rows. */
	private double getHighlightPosition() {
		double t = getHighlightProgress();
		return highlightStart + (highlightRow - highlightStart) * t * t * (3 - 2 * t);
	}

	/** Whether an animation is playing that the player has to wait for. */
	boolean isBusy() {
		return animation != null && animation != Animation.SQUASH;
	}

	/** Reveal the guess that was just added to the game. */
	void playReveal(Runnable onFinish) {
		typed = "";
		sync();
		play(Animation.REVEAL, REACT_DELAY + REACT_MILLIS + REVEAL_STAGGER * (COLUMNS - 1), onFinish);
	}

	/** Reveal the guess that was just added to the game, which is correct. */
	void playSolved(Runnable onFinish) {
		typed = "";
		sync();
		play(Animation.SOLVED, ROCK_MILLIS + SOLVED_STAGGER * (COLUMNS - 1) + SOLVED_PAUSE, onFinish);
	}

	/** Slide the rows. Call this before the game itself rolls over. */
	void playRoll(Runnable onFinish) {
		play(Animation.ROLL, getSlideUpDelay() + SLIDE_UP_MILLIS, onFinish);
	}

	/** Recolor the guesses. Call this after the game has rolled over. */
	void playRecolor(Runnable onFinish) {
		// the board still shows the previous word's colors, including those of
		// the row that was just discarded from the top
		oldMarks = List.copyOf(marks.subList(1, 1 + game.getGuesses().size()));
		oldColor = color;
		sync();
		play(Animation.RECOLOR, SPREAD_MILLIS + RECOLOR_COLUMN_STAGGER * (COLUMNS - 1)
				+ RECOLOR_ROW_STAGGER * Math.max(0, guesses.size() - 1), onFinish);
	}

	/** Show that the row being typed isn't a valid guess. */
	void playSquash() {
		play(Animation.SQUASH, SQUASH_MILLIS, null);
	}

	private void play(Animation animation, int duration, Runnable onFinish) {
		this.animation = animation;
		this.duration = duration;
		this.onFinish = onFinish;
		startNanos = System.nanoTime();
		elapsed = 0;
		updateHighlight();
		timer.start();
		repaint();
	}

	private void tick() {
		elapsed = (System.nanoTime() - startNanos) / 1_000_000.0;
		repaint();
		if (elapsed >= duration) {
			timer.stop();
			animation = null;
			Runnable callback = onFinish;
			onFinish = null;
			// this may start the next animation
			if (callback != null)
				callback.run();
			updateHighlight();
		}
	}

	/** The progress (from 0 to 1) of a tile whose part of the animation is delayed. */
	private double progress(double delay, double length) {
		return Math.clamp((elapsed - delay) / length, 0.0, 1.0);
	}

	/**
	 * Ease from 0 to a distance, going past it before settling. The overshoot is
	 * the same for every distance, so rows that move different distances don't
	 * collide when they bounce.
	 */
	private static double easeOutBack(double t, int distance) {
		double u = t - 1;
		return distance * (1 + u * u * u) + BOUNCE * (u * u * u + u * u);
	}

	/** Return where a tile is when nothing is animating, including its margin. */
	private Rectangle2D getTileBounds(int row, int column) {
		double pitch = Math.max(1,
				Math.min((getHeight() - 20.0) / RolloverGame.MAX_ROWS, getWidth() / (COLUMNS + 2.0)));
		double left = (getWidth() - pitch * COLUMNS) / 2;
		double top = (getHeight() - pitch * RolloverGame.MAX_ROWS) / 2;
		return new Rectangle2D.Double(left + column * pitch, top + row * pitch, pitch, pitch);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			int rowCount = RolloverGame.MAX_ROWS;
			if (animation == Animation.ROLL)
				rowCount += getDiscardCount();
			for (int row = 0; row < rowCount; row++)
				paintRow(g, row);
			paintHighlight(g);
		} finally {
			g.dispose();
		}
	}

	/** Outline the current row. This goes on top of the tiles, even while it slides past them. */
	private void paintHighlight(Graphics2D g0) {
		Rectangle2D r = getTileBounds(0, 0);
		double pitch = r.getWidth();
		double arc = pitch * 0.24;
		Shape outline = new RoundRectangle2D.Double(r.getX(), r.getY() + getHighlightPosition() * pitch,
				pitch * COLUMNS, pitch, arc, arc);
		Graphics2D g = (Graphics2D) g0.create();
		g.setStroke(impossible ? IMPOSSIBLE_STROKE : HIGHLIGHT_STROKE);
		if (animation == Animation.RECOLOR) {
			// fade to the next word's color
			g.setColor(oldColor);
			g.draw(outline);
			g.setComposite(AlphaComposite.SrcOver.derive((float) progress(0, SPREAD_MILLIS)));
		}
		g.setColor(color);
		g.draw(outline);
		g.dispose();
	}

	private void paintRow(Graphics2D g0, int row) {
		Rectangle2D r = getTileBounds(row, 0);
		double x = r.getX();
		double y = r.getY();
		double pitch = r.getWidth();
		if (animation == Animation.ROLL && (row == 0 || row == guesses.size() - 1)) {
			double t = getWheelTurn(0);
			// with only one or two guesses there's no row for the solved word to hang from
			boolean down = row > 1;
			if (down) {
				// hang from the row above, which is sliding up
				y -= pitch * getSlideDistance(1);
			} else {
				y -= pitch * WHEEL_RISE * t;
				if (row == 1) {
					// follow the bottom edge of the top row, and then roll up after it
					y -= pitch * (1 - new Wheel(t, false).getRowHeight());
					t = getWheelTurn(SECOND_ROLL_DELAY);
				}
			}
			paintRowOnWheel(g0, row, x, y, pitch, t, down);
			return;
		}
		Graphics2D g = (Graphics2D) g0.create();
		if (animation == Animation.ROLL) {
			// the empty rows also fill the gap left by the solved word
			y -= pitch * getSlideDistance(row < guesses.size() ? 1 : getDiscardCount());
			if (row >= RolloverGame.MAX_ROWS)
				g.setComposite(AlphaComposite.SrcOver.derive((float) progress(getSlideUpDelay(), SLIDE_UP_MILLIS)));
		}
		for (int column = 0; column < COLUMNS; column++)
			paintTile(g, row, column, x + column * pitch, y, pitch);
		g.dispose();
	}

	/** Return how far a wheel that starts after a delay has turned, from 0 to 1. */
	private double getWheelTurn(int delay) {
		return Math.pow(progress(delay, DISCARD_MILLIS), 1.2);
	}

	/** Return when the rows below the top row start to slide up. */
	private int getSlideUpDelay() {
		return guesses.size() == 2 ? SLIDE_UP_DELAY + SECOND_ROLL_EXTRA_DELAY : SLIDE_UP_DELAY;
	}

	/** Return how many rows a row has moved up so far, if it's going to move a given number of rows. */
	private double getSlideDistance(int rows) {
		return easeOutBack(progress(getSlideUpDelay(), SLIDE_UP_MILLIS), rows);
	}

	/**
	 * A row that is attached to the front of a wheel, which turns up and away from the
	 * viewer until the row is edge-on. All distances are in tiles, and heights are
	 * relative to the viewer's eyes. To roll down, turn this upside down.
	 */
	private static class Wheel {
		final double viewDistance;
		final double sin;
		final double cos;
		/** The middle of the row. */
		final double middleHeight;
		final double middleDistance;
		/** Where the edges of the row appear. The near edge starts at the bottom. */
		final double farEdge;
		final double nearEdge;

		/** @param t how far the wheel has turned, from 0 to 1. */
		Wheel(double t, boolean down) {
			double radius = down ? DOWN_WHEEL_RADIUS : WHEEL_RADIUS;
			viewDistance = down ? DOWN_WHEEL_VIEW_DISTANCE : WHEEL_VIEW_DISTANCE;
			double reach = viewDistance + radius;
			// the angle where the viewer sees the row edge-on
			double maxAngle = Math.acos(radius / Math.hypot(reach, WHEEL_EYE_HEIGHT))
					+ Math.atan2(WHEEL_EYE_HEIGHT, reach);
			sin = Math.sin(maxAngle * t);
			cos = Math.cos(maxAngle * t);
			middleHeight = radius * sin - WHEEL_EYE_HEIGHT;
			middleDistance = viewDistance + radius * (1 - cos);
			farEdge = (middleHeight + cos / 2) * getScale(0.5);
			nearEdge = (middleHeight - cos / 2) * getScale(-0.5);
		}

		/** Return how large a line of the row appears, from 0.5 at its far edge to -0.5 at its near edge. */
		double getScale(double line) {
			return viewDistance / (middleDistance + line * sin);
		}

		/** Return which line of the row appears at a height. */
		double getLine(double height) {
			return (viewDistance * middleHeight - height * middleDistance) / (height * sin - viewDistance * cos);
		}

		/** Return how tall the row appears. */
		double getRowHeight() {
			return farEdge - nearEdge;
		}
	}

	/**
	 * Paint a row that is attached to the front of a wheel, which turns up (or down)
	 * and away from the viewer until the row is edge-on and vanishes. Rolling down is
	 * a mirror image of rolling up, except the edge nearest the viewer (the top)
	 * always stays as wide as the board.
	 * <p>
	 * Java2D can't draw in perspective, so this paints the row to an image and then
	 * looks up where each pixel on the screen comes from.
	 *
	 * @param y    where the top edge of the row appears.
	 * @param t    how far the wheel has turned, from 0 to 1.
	 * @param down whether to roll down instead of up.
	 */
	private void paintRowOnWheel(Graphics2D g0, int row, double x, double y, double pitch, double t,
			boolean down) {
		if (t >= 1)
			return;
		Wheel wheel = new Wheel(t, down);

		// work in the screen's pixels, so this is sharp on high resolution screens
		AffineTransform transform = g0.getTransform();
		double pixels = transform.getScaleX();
		double unit = pitch * pixels;
		BufferedImage source = new BufferedImage((int) Math.ceil(unit * COLUMNS), (int) Math.ceil(unit),
				BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D sourceGraphics = source.createGraphics();
		sourceGraphics.setRenderingHints(g0.getRenderingHints());
		sourceGraphics.scale(pixels, pixels);
		for (int column = 0; column < COLUMNS; column++)
			paintTile(sourceGraphics, row, column, column * pitch, 0, pitch);
		sourceGraphics.dispose();

		double centerX = transform.getTranslateX() + (x + pitch * COLUMNS / 2) * pixels;
		double topY = transform.getTranslateY() + y * pixels;
		int firstY = (int) Math.floor(topY);
		int height = (int) Math.ceil(topY + wheel.getRowHeight() * unit) - firstY;
		// the bottom edge is a little wider at first, because it swings toward the viewer
		int firstX = (int) Math.floor(centerX - source.getWidth() * 0.55);
		int width = (int) Math.ceil(source.getWidth() * 1.1) + 1;
		if (height <= 0)
			return;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
		int[] sourcePixels = ((DataBufferInt) source.getRaster().getDataBuffer()).getData();
		int[] imagePixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		for (int imageY = 0; imageY < height; imageY++) {
			double fromTop = (firstY + imageY + 0.5 - topY) / unit;
			double line = wheel.getLine(down ? wheel.nearEdge + fromTop : wheel.farEdge - fromTop);
			if (Math.abs(line) > 0.5)
				continue;
			// every horizontal line in the row stays horizontal, so all of this line has the same scale
			double scale = wheel.getScale(line);
			if (down)
				// relative to the edge of the tiles nearest the viewer
				scale /= wheel.getScale(TILE_GAP - 0.5);
			double sourceY = (down ? 0.5 + line : 0.5 - line) * source.getHeight() - 0.5;
			for (int imageX = 0; imageX < width; imageX++) {
				double sourceX = (firstX + imageX + 0.5 - centerX) / scale + source.getWidth() / 2.0 - 0.5;
				imagePixels[imageY * width + imageX] = interpolate(sourcePixels, source.getWidth(),
						source.getHeight(), sourceX, sourceY);
			}
		}

		Graphics2D g = (Graphics2D) g0.create();
		g.setTransform(new AffineTransform());
		g.drawImage(image, firstX, firstY, null);
		g.dispose();
	}

	/** Blend the four pixels around a point. Everything outside the image is transparent. */
	private static int interpolate(int[] pixels, int width, int height, double x, double y) {
		int left = (int) Math.floor(x);
		int top = (int) Math.floor(y);
		if (left < -1 || left >= width || top < -1 || top >= height)
			return 0;
		double alpha = 0, red = 0, green = 0, blue = 0;
		for (int py = Math.max(0, top); py <= Math.min(height - 1, top + 1); py++)
			for (int px = Math.max(0, left); px <= Math.min(width - 1, left + 1); px++) {
				double weight = (1 - Math.abs(x - px)) * (1 - Math.abs(y - py));
				int argb = pixels[py * width + px];
				alpha += weight * (argb >>> 24);
				red += weight * (argb >> 16 & 0xff);
				green += weight * (argb >> 8 & 0xff);
				blue += weight * (argb & 0xff);
			}
		return (int) (alpha + 0.5) << 24 | (int) (red + 0.5) << 16 | (int) (green + 0.5) << 8 | (int) (blue + 0.5);
	}

	private void paintTile(Graphics2D g0, int row, int column, double x, double y, double pitch) {
		String text = row < guesses.size() ? guesses.get(row) : row == guesses.size() ? typed : "";
		Mark mark = row < guesses.size() ? marks.get(row)[column] : null;
		// the color that's being covered up, and how far the new color has spread
		Mark oldMark = null;
		double spread = 1;
		double scaleX = 1;
		double scaleY = 1;
		double angle = 0;
		double letterScale = 1;

		boolean newestGuess = row == guesses.size() - 1;
		if (animation == Animation.REVEAL && newestGuess) {
			spread = progress(column * REVEAL_STAGGER, SPREAD_MILLIS);
			double t = progress(column * REVEAL_STAGGER + REACT_DELAY, REACT_MILLIS);
			switch (mark) {
				case CORRECT -> scaleX = scaleY = 1 + 0.18 * Math.sin(t * Math.PI);
				case PRESENT -> angle = 0.3 * Math.sin(t * Math.PI * 4) * (1 - t);
				case ABSENT -> scaleX = scaleY = 1 - 0.14 * Math.sin(t * Math.PI);
			}
		} else if (animation == Animation.RECOLOR && row < guesses.size()) {
			oldMark = oldMarks.get(row)[column];
			spread = progress(row * RECOLOR_ROW_STAGGER + column * RECOLOR_COLUMN_STAGGER, SPREAD_MILLIS);
		} else if (animation == Animation.SOLVED && newestGuess) {
			spread = progress(column * SOLVED_STAGGER, SPREAD_MILLIS);
			double t = progress(column * SOLVED_STAGGER, ROCK_MILLIS);
			// counterclockwise, then clockwise past the middle, then back upright
			angle = -Math.toRadians(ROCK_DEGREES) * Math.sin(t * 2 * Math.PI);
		} else if (row == guesses.size()) {
			if (animation == Animation.SQUASH) {
				double t = progress(0, SQUASH_MILLIS);
				double squash = Math.sin(t * Math.PI * 3) * (1 - t);
				scaleX = 1 + 0.1 * squash;
				// barely stretch when it springs back, so it doesn't cover the row above
				scaleY = 1 - (squash > 0 ? 0.55 : 0.12) * squash;
			}
			if (column == typed.length() - 1) {
				double t = Math.clamp((System.nanoTime() - stampNanos) / 1_000_000.0 / STAMP_MILLIS, 0.0, 1.0);
				letterScale = 1 + STAMP_ZOOM * (1 - t) * (1 - t);
			}
		}

		Graphics2D g = (Graphics2D) g0.create();
		double centerX = x + pitch / 2;
		double centerY = y + pitch / 2;
		// a squashed tile stays on the bottom of its cell
		double anchorY = animation == Animation.SQUASH ? y + pitch : centerY;
		g.rotate(angle, centerX, centerY);
		scale(g, scaleX, scaleY, centerX, anchorY);

		double gap = pitch * TILE_GAP;
		Rectangle2D r = new Rectangle2D.Double(x + gap, y + gap, pitch - 2 * gap, pitch - 2 * gap);
		double arc = pitch * 0.14;
		RoundRectangle2D shape = new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), arc,
				arc);
		String letter = column < text.length() ? text.substring(column, column + 1) : "";
		// a new guess looks like it did while it was typed until its colors spread
		boolean revealing = newestGuess && (animation == Animation.REVEAL || animation == Animation.SOLVED);
		Placement placement = (revealing || row == guesses.size()) && !letter.isEmpty() ? placements.get(column)
				: Placement.UNKNOWN;
		double letterSize = pitch * 0.75 * letterScale;
		if (mark == null || spread < 1)
			if (placement == Placement.CERTAIN)
				paintFace(g, shape, Mark.CORRECT, color, letter, letterSize, null);
			else
				paintFace(g, shape, oldMark, oldColor, letter, letterSize, null);
			if (placement == Placement.IMPOSSIBLE)
				Theme.paintDashedOutline(g, shape, color);
		if (mark != null) {
			// far enough to reach the corners
			double radius = pitch * 0.65 * spread;
			Shape spot = spread < 1
					? new Ellipse2D.Double(centerX - radius, centerY - radius, 2 * radius, 2 * radius)
					: null;
			paintFace(g, shape, mark, color, letter, letterSize, spot);
		}
		g.dispose();
	}

	/**
	 * Paint a tile and its letter.
	 *
	 * @param mark    if this is null then the tile is only an outline.
	 * @param visible the only part to paint, or null to paint everything.
	 */
	private static void paintFace(Graphics2D g0, RoundRectangle2D shape, Mark mark, Color color, String letter,
			double letterSize, Shape visible) {
		Graphics2D g = (Graphics2D) g0.create();
		if (mark != null) {
			Theme.paintTile(g, shape, mark, color, visible);
			g.setColor(Theme.getLetterColor(mark, color));
		} else {
			g.setColor(letter.isEmpty() ? Theme.EMPTY_BORDER : Theme.TYPED_BORDER);
			g.setStroke(new BasicStroke(1.5f));
			g.draw(shape);
			g.setColor(Theme.TEXT);
		}
		if (!letter.isEmpty()) {
			if (visible != null)
				g.clip(visible);
			g.setFont(Theme.letterFont(letterSize));
			Theme.paintCentered(g, letter, shape.getBounds2D());
		}
		g.dispose();
	}

	private static void scale(Graphics2D g, double scaleX, double scaleY, double anchorX, double anchorY) {
		g.translate(anchorX, anchorY);
		g.scale(scaleX, scaleY);
		g.translate(-anchorX, -anchorY);
	}
}
