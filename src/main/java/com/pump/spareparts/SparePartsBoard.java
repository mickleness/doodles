package com.pump.spareparts;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import com.pump.spareparts.SparePartsGame.Cell;
import com.pump.spareparts.SparePartsGame.Move;
import com.pump.rollover.Theme;

/**
 * Shows four words. Once the player knows which one to take apart, that's above the three
 * words to change. The player drags letters
 * onto the words, between them, or off of them again. They can also click a letter, and then
 * click where it goes. Hints appear beside the words: the
 * letters that belong to a word on the left, and dots and marks on the right.
 */
class SparePartsBoard extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int TILE_SIZE = 68;
	private static final int PITCH = TILE_SIZE + 8;
	private static final int ARC = 10;
	/** The width of the sloped edges that make a tile look raised. */
	private static final int BEVEL = 1;
	/** The space on each side of the tiles, for hints. */
	private static final int SIDE = 84;
	/** The size of the letters beside the word they go on. */
	private static final int SMALL_TILE_SIZE = 32;
	private static final int DOT_SIZE = 10;
	private static final int MARK_SIZE = 28;
	private static final int SMALL_MARK_SIZE = 18;
	private static final int TOP = 12;
	/** The top of the first word below the starting word. */
	private static final int WORDS_TOP = TOP + TILE_SIZE + 44;
	private static final int WIDTH = 2 * SIDE + SparePartsPuzzle.WORD_LENGTH * PITCH - (PITCH - TILE_SIZE);
	private static final int HEIGHT = WORDS_TOP + 3 * PITCH + 8;

	static final Color LETTER_COLOR = Theme.getRoundColor(3);
	static final Color NEW_WORD_COLOR = Theme.getRoundColor(1);
	private static final Color RIGHT_COLOR = Theme.getRoundColor(2);
	private static final Color WRONG_COLOR = Theme.getRoundColor(4);
	/** How many pixels the mouse can move during a click. More than that is a drag. */
	private static final int CLICK_SLOP = 4;
	private static final int BLINK_COUNT = 3;
	private static final int BLINK_MILLIS = 220;
	private static final Color WORD_TILE = new Color(0x3A3A3C);

	private SparePartsGame game;
	/** Called after the player moves or selects a letter, with the reason if a move wasn't allowed. */
	private final Consumer<Move> onMove;

	/** The letter the player clicked, which goes wherever they click next, or -1. */
	private int selected = -1;
	/** Where the mouse was pressed, or null if it isn't pressed or after a drag starts. */
	private Point pressPoint;
	/** The movable letter that was pressed, or -1. */
	private int pressedLetter = -1;

	/** The letter being dragged, or -1. */
	private int dragged = -1;
	/** The top left corner of the dragged letter. */
	private final Point dragLocation = new Point();
	/** Where the mouse is in the dragged letter. */
	private final Point dragOffset = new Point();

	/** Decides which letters the player can pick for a hint, or null if they aren't picking one. */
	private IntPredicate pickable;
	/** Called with the letter the player picked, or -1 if they clicked something else. */
	private IntConsumer onPick;

	/** How many more times the wrong marks turn off or on. They're off when this is odd. */
	private int blinksLeft;
	private final Timer blinkTimer = new Timer(BLINK_MILLIS, e -> blink());

	/** The word that a hint just said a letter belongs to. */
	private int confirmedRow;
	/** How many more times the outline around that word turns off or on. It's on when this is odd. */
	private int confirmBlinksLeft;
	private final Timer confirmTimer = new Timer(BLINK_MILLIS, e -> blinkConfirmation());

	SparePartsBoard(Consumer<Move> onMove) {
		this.onMove = onMove;
		setPreferredSize(new Dimension(WIDTH, HEIGHT));
		setMinimumSize(getPreferredSize());
		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				if (!SwingUtilities.isLeftMouseButton(e))
					return;
				if (pickable != null)
					pick(e.getPoint());
				else
					startPress(e.getPoint());
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				if (pressPoint != null)
					startDragIfMoved(e.getPoint());
				if (dragged != -1)
					moveDrag(e.getPoint());
			}

			@Override
			public void mouseReleased(MouseEvent e) {
				if (SwingUtilities.isLeftMouseButton(e)) {
					if (pressPoint != null)
						startDragIfMoved(e.getPoint());
					if (pressPoint != null) {
						click(pressPoint, pressedLetter);
					} else if (dragged != -1) {
						moveDrag(e.getPoint());
						drop();
					}
				}
				updateCursor(e.getPoint());
			}

			@Override
			public void mouseMoved(MouseEvent e) {
				updateCursor(e.getPoint());
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
	}

	void setGame(SparePartsGame game) {
		this.game = game;
		blinkTimer.stop();
		blinksLeft = 0;
		confirmTimer.stop();
		confirmBlinksLeft = 0;
		cancelMove();
	}

	/** Let the player pick a letter for a hint, instead of moving one. */
	void startPicking(IntPredicate pickable, IntConsumer onPick) {
		cancelMove();
		this.pickable = pickable;
		this.onPick = onPick;
	}

	void stopPicking() {
		pickable = null;
		onPick = null;
		repaint();
	}

	private void pick(Point p) {
		int letter = getLetterAt(p);
		onPick.accept(letter != -1 && pickable.test(letter) ? letter : -1);
	}

	/** Blink the marks beside the wrong words. They stay visible afterwards. */
	void startBlinking() {
		blinksLeft = 2 * BLINK_COUNT - 1;
		blinkTimer.restart();
		repaint();
	}

	private void blink() {
		if (--blinksLeft <= 0)
			blinkTimer.stop();
		repaint();
	}

	/** Whether the marks beside the wrong words are in the visible part of a blink. */
	boolean isWrongMarkVisible() {
		return blinksLeft % 2 == 0;
	}

	/** Blink an outline around a word, to show that a letter is already on the right one. */
	void startConfirming(int row) {
		confirmedRow = row;
		confirmBlinksLeft = 2 * BLINK_COUNT - 1;
		confirmTimer.restart();
		repaint();
	}

	private void blinkConfirmation() {
		if (--confirmBlinksLeft <= 0)
			confirmTimer.stop();
		repaint();
	}

	/** Whether the outline around the confirmed word is in the visible part of a blink. */
	boolean isConfirmationVisible() {
		return confirmBlinksLeft % 2 == 1;
	}

	/** Whether the player clicked a letter, and hasn't clicked where it goes yet. */
	boolean isLetterSelected() {
		return selected != -1;
	}

	/** Put the letter that's being dragged back where it was, and deselect the one that's selected. */
	void cancelMove() {
		pressPoint = null;
		selected = dragged = -1;
		if (game != null)
			game.releaseSource();
		repaint();
	}

	/** Return the left edge of the board, which is centered in this component. */
	private int getLeft() {
		return (getWidth() - WIDTH) / 2 + SIDE;
	}

	private Rectangle2D getBounds(Cell cell) {
		return new Rectangle2D.Double(getLeft() + cell.column() * PITCH, getTop(cell.row()), TILE_SIZE, TILE_SIZE);
	}

	/** Return the top of a word. They're evenly spaced until the player knows which one goes above the others. */
	private double getTop(int row) {
		int source = game.getSourceRow();
		if (!game.isStartingWordShown())
			return TOP + row * (WORDS_TOP + 2 * PITCH - TOP) / 3.0;
		return row == source ? TOP : WORDS_TOP + (row < source ? row : row - 1) * PITCH;
	}

	private Rectangle2D getSourceBounds(int letter) {
		return getBounds(new Cell(game.getSourceRow(), letter));
	}

	/** Return where a letter is when it isn't being dragged. */
	private Rectangle2D getLetterBounds(int letter) {
		Cell cell = game.getCell(letter);
		if (cell != null)
			return getBounds(cell);
		int row = game.getFoundRow(letter);
		return row == -1 ? getSourceBounds(letter) : getSideBounds(letter, row);
	}

	/** Return where a letter waits beside the word it goes on. */
	private Rectangle2D getSideBounds(int letter, int row) {
		int[] waiting = IntStream.range(0, SparePartsPuzzle.WORD_LENGTH)
				.filter(i -> game.getCell(i) == null && game.getFoundRow(i) == row).toArray();
		int spacing = SMALL_TILE_SIZE + 4;
		int index = Arrays.binarySearch(waiting, letter);
		double top = getBounds(new Cell(row, 0)).getCenterY() - (waiting.length * spacing - 4) / 2.0;
		return new Rectangle2D.Double(getLeft() - 14 - SMALL_TILE_SIZE, top + index * spacing, SMALL_TILE_SIZE,
				SMALL_TILE_SIZE);
	}

	/** Return the tile at a point, no matter which letter is on top, or null. */
	private Cell getCellAt(Point p) {
		for (int row = 0; row < game.getRowCount(); row++) {
			for (int column = 0; column < SparePartsPuzzle.WORD_LENGTH; column++) {
				Cell cell = new Cell(row, column);
				if (getBounds(cell).contains(p))
					return cell;
			}
		}
		return null;
	}

	/** Return the letter of the source word at a point, or -1. */
	private int getLetterAt(Point p) {
		if (game.getSourceRow() == -1)
			return -1;
		for (int letter = 0; letter < SparePartsPuzzle.WORD_LENGTH; letter++) {
			if (getLetterBounds(letter).contains(p))
				return letter;
		}
		return -1;
	}

	private void updateCursor(Point p) {
		int letter = getLetterAt(p);
		boolean hand;
		if (game.getSourceRow() == -1)
			hand = getCellAt(p) != null;
		else if (pickable != null)
			hand = letter != -1 && pickable.test(letter);
		else
			hand = letter != -1 && game.isMovable(letter) || selected != -1 && isDestination(p);
		setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
	}

	/** Whether the selected letter can go where a point is. */
	private boolean isDestination(Point p) {
		Cell target = getTargetAt(p.x, p.y);
		return target == null ? isOnSource(p) : game.checkMove(selected, target) == Move.ALLOWED;
	}

	private boolean isOnSource(Point p) {
		Cell cell = getCellAt(p);
		return cell != null && cell.row() == game.getSourceRow();
	}

	/** This might turn into a click or a drag. */
	private void startPress(Point p) {
		Cell cell = getCellAt(p);
		if (game.getSourceRow() == -1 && cell != null)
			game.chooseSource(cell.row());
		int letter = getLetterAt(p);
		if (selected == -1 && letter == -1 && cell != null && !game.isStartingWordShown()
				&& cell.row() != game.getSourceRow())
			onMove.accept(Move.OTHER_SOURCE);
		if (letter != -1 && !game.isMovable(letter))
			letter = -1;
		if (letter == -1 && selected == -1)
			return;
		pressPoint = p;
		pressedLetter = letter;
		repaint();
	}

	/** Start dragging the letter that was pressed, if the mouse moved too far for a click. */
	private void startDragIfMoved(Point p) {
		if (pressedLetter == -1 || pressPoint.distance(p) <= CLICK_SLOP)
			return;
		Point start = pressPoint;
		pressPoint = null;
		if (selected != -1) {
			selected = -1;
			onMove.accept(Move.ALLOWED);
		}
		startDrag(pressedLetter, start);
	}

	/**
	 * Select a letter, or move the one that's already selected. If it can't go there, it stays
	 * selected.
	 *
	 * @param letter the movable letter at this point, or -1.
	 */
	private void click(Point p, int letter) {
		pressPoint = null;
		Cell target = getTargetAt(p.x, p.y);
		Move move = Move.ALLOWED;
		if (selected == -1) {
			selected = letter;
		} else if (letter == selected) {
			cancelMove();
		} else if (target != null) {
			move = game.place(selected, target);
			if (move == Move.ALLOWED)
				cancelMove();
		} else if (letter != -1) {
			selected = letter;
		} else {
			// clicking the starting word takes the letter back, and clicking anything else only deselects it
			if (isOnSource(p))
				game.remove(selected);
			cancelMove();
		}
		onMove.accept(move);
	}

	private void startDrag(int letter, Point p) {
		dragged = letter;
		Rectangle2D r = getLetterBounds(letter);
		// a small tile grows to its full size when it's dragged
		double scale = TILE_SIZE / r.getWidth();
		dragOffset.setLocation((p.x - r.getX()) * scale, (p.y - r.getY()) * scale);
		moveDrag(p);
	}

	private void moveDrag(Point p) {
		dragLocation.setLocation(p.x - dragOffset.x, p.y - dragOffset.y);
		repaint();
	}

	/** Return the cell that the center of the dragged letter is over, or null. */
	private Cell getTarget() {
		return getTargetAt(dragLocation.x + TILE_SIZE / 2.0, dragLocation.y + TILE_SIZE / 2.0);
	}

	/** Return the cell at a point that a letter could be put on, or null. */
	private Cell getTargetAt(double x, double y) {
		// include half of the gap around each tile, so there's nowhere in a word to miss
		double column = Math.floor((x - getLeft() + (PITCH - TILE_SIZE) / 2.0) / PITCH);
		if (column < 0 || column >= SparePartsPuzzle.WORD_LENGTH)
			return null;
		double margin = (PITCH - TILE_SIZE) / 2.0;
		for (int row = 0; row < game.getRowCount(); row++) {
			double top = getTop(row) - margin;
			if (row != game.getSourceRow() && y >= top && y < top + PITCH)
				return new Cell(row, (int) column);
		}
		return null;
	}

	/** A letter that's dropped away from the words goes back to where it started. */
	private void drop() {
		Cell target = getTarget();
		Move move = Move.ALLOWED;
		if (target == null)
			game.remove(dragged);
		else
			move = game.place(dragged, target);
		cancelMove();
		onMove.accept(move);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			for (int row = 0; row < game.getRowCount(); row++) {
				if (row != game.getSourceRow())
					paintRow(g, row);
			}
			boolean solved = game.isSolved() && !game.isSolutionShown();
			if (solved)
				paintCongratulations(g);
			int letterCount = game.getSourceRow() == -1 ? 0 : SparePartsPuzzle.WORD_LENGTH;
			for (int letter = 0; letter < letterCount; letter++) {
				if (!solved && (game.getCell(letter) != null || game.getFoundRow(letter) != -1 || letter == dragged))
					paintOutline(g, getSourceBounds(letter), Theme.EMPTY_BORDER, 2);
				if (letter != dragged)
					paintLetter(g, letter, getLetterBounds(letter));
				if (pickable != null && pickable.test(letter) || letter == selected)
					paintOutline(g, getLetterBounds(letter), Theme.TEXT, 3);
			}
			if (game.getSourceRow() != -1 && game.isRowWrong(game.getSourceRow()) && isWrongMarkVisible())
				paintCross(g, getMarkX(), getSourceBounds(0).getCenterY(), MARK_SIZE);
			if (isConfirmationVisible()) {
				Rectangle2D r = getBounds(new Cell(confirmedRow, 0));
				r.add(getBounds(new Cell(confirmedRow, SparePartsPuzzle.WORD_LENGTH - 1)));
				paintOutline(g, new Rectangle2D.Double(r.getX() - 4, r.getY() - 4, r.getWidth() + 8, r.getHeight() + 8),
						RIGHT_COLOR, 4);
			}
			// these overlap the next word, so they have to be last
			for (int letter = 0; letter < letterCount; letter++) {
				if (letter != dragged && game.isLetterRight(letter) && !game.isRowLocked(game.getCell(letter).row())) {
					Rectangle2D r = getLetterBounds(letter);
					paintCheckMark(g, r.getCenterX(), r.getMaxY() + 1, SMALL_MARK_SIZE);
				}
			}
			if (dragged != -1)
				paintDragged(g);
		} finally {
			g.dispose();
		}
	}

	/** Paint a message where the source word was, because all of its letters are gone. */
	private void paintCongratulations(Graphics2D g) {
		g.setFont(Theme.displayFont(60));
		g.setColor(Theme.TEXT);
		Theme.paintCentered(g, "Good Job!", new Rectangle2D.Double(0, TOP, getWidth(), TILE_SIZE));
	}

	/** Paint a word without any of the letters on top of it. */
	private void paintRow(Graphics2D g, int row) {
		String word = game.getWord(row);
		Color color = isShownAsWord(row) ? NEW_WORD_COLOR : WORD_TILE;
		for (int column = 0; column < word.length(); column++)
			paintTile(g, word.charAt(column), getBounds(new Cell(row, column)), color);
		if (game.isDotsShown())
			paintDots(g, row);
		Rectangle2D last = getBounds(new Cell(row, word.length() - 1));
		double x = getMarkX();
		if (game.isRowLocked(row))
			paintCheckMark(g, x, last.getCenterY(), MARK_SIZE);
		else if (game.isRowWrong(row) && !isLifted(row) && isWrongMarkVisible())
			paintCross(g, x, last.getCenterY(), MARK_SIZE);
	}

	/** Return the center of the marks beside the words. */
	private double getMarkX() {
		return getLeft() + (SparePartsPuzzle.WORD_LENGTH - 1) * PITCH + TILE_SIZE + SIDE - 10 - MARK_SIZE / 2.0;
	}

	/** Whether to highlight a word that was changed into a real word. It isn't while one of its letters is being dragged. */
	private boolean isShownAsWord(int row) {
		return !isLifted(row) && game.isHighlighted(row);
	}

	/** Whether the letter that's being dragged came from a word. */
	private boolean isLifted(int row) {
		return dragged != -1 && game.getCell(dragged) != null && game.getCell(dragged).row() == row;
	}

	/** Paint one dot for each letter that goes on a word, and fill in one for each letter that's there. They match the word's color. */
	private void paintDots(Graphics2D g, int row) {
		int required = game.getRequiredCount(row);
		int placed = game.getPlacedCount(row) - (isLifted(row) ? 1 : 0);
		Rectangle2D last = getBounds(new Cell(row, SparePartsPuzzle.WORD_LENGTH - 1));
		int spacing = DOT_SIZE + 6;
		double y = last.getCenterY() - (required * spacing - 6) / 2.0;
		for (int i = 0; i < required; i++) {
			g.setColor(isShownAsWord(row) ? NEW_WORD_COLOR : i < placed ? LETTER_COLOR : Theme.KEY);
			Ellipse2D dot = new Ellipse2D.Double(last.getMaxX() + 16, y + i * spacing, DOT_SIZE, DOT_SIZE);
			g.setStroke(new BasicStroke(2));
			g.draw(dot);
			if (i < placed)
				g.fill(dot);
		}
	}

	static void paintCheckMark(Graphics2D g, double centerX, double centerY, double size) {
		Path2D path = new Path2D.Double();
		path.moveTo(centerX - size * 0.42, centerY + size * 0.02);
		path.lineTo(centerX - size * 0.12, centerY + size * 0.32);
		path.lineTo(centerX + size * 0.42, centerY - size * 0.32);
		paintMark(g, path, RIGHT_COLOR, size);
	}

	private static void paintCross(Graphics2D g, double centerX, double centerY, double size) {
		double d = size * 0.34;
		Path2D path = new Path2D.Double();
		path.moveTo(centerX - d, centerY - d);
		path.lineTo(centerX + d, centerY + d);
		path.moveTo(centerX + d, centerY - d);
		path.lineTo(centerX - d, centerY + d);
		paintMark(g, path, WRONG_COLOR, size);
	}

	/** Paint a mark with a dark edge, so it's visible on top of tiles. */
	private static void paintMark(Graphics2D g, Path2D path, Color color, double size) {
		float width = (float) (size * 0.2);
		g.setColor(Theme.BACKGROUND);
		g.setStroke(new BasicStroke(width + 5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(path);
		g.setColor(color);
		g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(path);
	}

	private void paintLetter(Graphics2D g, int letter, Rectangle2D r) {
		Cell cell = game.getCell(letter);
		boolean newWord = cell != null && letter != dragged && isShownAsWord(cell.row());
		paintTile(g, game.getWord(game.getSourceRow()).charAt(letter), r, newWord ? NEW_WORD_COLOR : LETTER_COLOR);
		// keep showing which letters were added
		if (newWord)
			paintOutline(g, r, LETTER_COLOR, 3);
	}

	private void paintDragged(Graphics2D g) {
		Cell target = getTarget();
		if (target != null && game.checkMove(dragged, target) == Move.ALLOWED)
			paintOutline(g, getBounds(target), Theme.TEXT, 3);
		for (int i = 5; i > 0; i--) {
			g.setColor(new Color(0, 0, 0, 28));
			g.fill(new RoundRectangle2D.Double(dragLocation.x - i, dragLocation.y + 4 - i, TILE_SIZE + 2 * i,
					TILE_SIZE + 2 * i, ARC + 2 * i, ARC + 2 * i));
		}
		paintLetter(g, dragged, new Rectangle2D.Double(dragLocation.x, dragLocation.y, TILE_SIZE, TILE_SIZE));
	}

	/**
	 * Paint a tile that looks slightly raised: a flat face, and four sloped edges that meet at
	 * 45 degree angles. The light comes from the top left.
	 */
	static void paintTile(Graphics2D g, char letter, Rectangle2D r, Color color) {
		double scale = r.getWidth() / TILE_SIZE;
		double bevel = BEVEL * scale;
		Shape tile = new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), ARC * scale, ARC * scale);
		// this is behind the edges, so there aren't any gaps where they meet
		g.setColor(color);
		g.fill(tile);
		double left = r.getX(), top = r.getY(), right = r.getMaxX(), bottom = r.getMaxY();
		Rectangle2D face = new Rectangle2D.Double(left + bevel, top + bevel, r.getWidth() - 2 * bevel,
				r.getHeight() - 2 * bevel);
		paintEdge(g, tile, face, left, top, right, top, blend(color, Color.white, 0.4));
		paintEdge(g, tile, face, left, bottom, left, top, blend(color, Color.white, 0.2));
		paintEdge(g, tile, face, right, top, right, bottom, blend(color, Color.black, 0.25));
		paintEdge(g, tile, face, right, bottom, left, bottom, blend(color, Color.black, 0.45));
		g.setColor(color);
		g.fill(face);
		g.setColor(Theme.getContrastingColor(color));
		g.setFont(Theme.letterFont(r.getHeight() * 0.8));
		Theme.paintCentered(g, String.valueOf(Character.toUpperCase(letter)), r);
	}

	/** Paint the edge between two corners of a tile. The face covers the part that's too deep. */
	private static void paintEdge(Graphics2D g, Shape tile, Rectangle2D face, double x1, double y1, double x2, double y2,
			Color color) {
		Path2D triangle = new Path2D.Double();
		triangle.moveTo(x1, y1);
		triangle.lineTo(x2, y2);
		triangle.lineTo(face.getCenterX(), face.getCenterY());
		triangle.closePath();
		Area edge = new Area(triangle);
		edge.intersect(new Area(tile));
		g.setColor(color);
		g.fill(edge);
	}

	/** Mix two colors, where 0 is only the first one and 1 is only the second one. */
	private static Color blend(Color a, Color b, double amount) {
		return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * amount),
				(int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
				(int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * amount));
	}

	static void paintOutline(Graphics2D g, Rectangle2D r, Color color, float width) {
		g.setColor(color);
		g.setStroke(new BasicStroke(width));
		g.draw(new RoundRectangle2D.Double(r.getX() + width / 2, r.getY() + width / 2, r.getWidth() - width,
				r.getHeight() - width, ARC - width, ARC - width));
	}
}
