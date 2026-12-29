package com.pump.spareparts;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.swing.JComponent;
import javax.swing.Timer;

import com.pump.rollover.Theme;
import com.pump.words.WordList;

/**
 * Three rows of words that trade letters to make new words. This decorates the opening screen. The web
 * version is in trading.js, which also has another layout for big windows.
 */
class TradingWords extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int ROW_COUNT = 3;
	private static final int COLOR_COUNT = 5;
	/** The gap between tiles, and the space around them for tiles that pulse. These are relative to a tile. */
	private static final double GAP = 0.12;
	private static final double MARGIN = 0.15;
	/** How much bigger tiles get when they pulse or move. */
	private static final double GROWTH = 0.13;
	private static final int PULSE_COUNT = 2;
	/** How thick the border around a tile that's about to be covered is, relative to a tile. */
	private static final double BORDER = 0.08;
	private static final double BORDER_OPACITY = 0.3;
	/** The tiles are small and dim so they don't compete with the controls. These are the same as Rollover's background. */
	private static final int MAX_TILE_SIZE = 36;
	private static final double OPACITY = 0.4;
	/** How far a tile's shadow reaches, in pixels. */
	private static final int SHADOW = 5;

	/** In seconds. */
	private static final double MIN_REST = 1.4;
	private static final double MAX_REST = 2.6;
	private static final double PULSE_TIME = 1.1;
	private static final double SLIDE_TIME = 0.75;
	/** The time between one letter leaving and the next. */
	private static final double SLIDE_DELAY = 0.12;
	private static final double REPLACE_TIME = 1.4;

	private enum Phase {
		/** Nothing moves. */
		REST,
		/** The letters that are about to move get bigger and smaller. */
		PULSE,
		/** The letters move to another word. */
		SLIDE,
		/** New words push the old ones out of the window. */
		REPLACE
	}

	private record Tile(char letter, Color color) {
	}

	private final Random random = new Random();
	private List<Tile[]> rows = createRows();
	/** The rows that are sliding out of the window, or null. */
	private List<Tile[]> oldRows;
	/** Every word since the last time the rows were replaced, so words don't change back. */
	private final Set<String> used = new HashSet<>(getWords());
	private WordTrade trade;
	/** The tiles that are changing words, in the same order as the trade's columns. */
	private List<Tile> moving = List.of();
	private Phase phase;
	private double elapsed;
	private double duration;

	private long lastNanos;
	private final Timer timer = new Timer(16, e -> tick());

	TradingWords() {
		setPreferredSize(new Dimension(380, 142));
		// the tiles shrink to make space for the Today button
		setMinimumSize(new Dimension(380, 125));
		rest();
		addHierarchyListener(e -> {
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0)
				return;
			lastNanos = System.nanoTime();
			if (isShowing())
				timer.start();
			else
				timer.stop();
		});
	}

	/** Every row starts with its own color. */
	private List<Tile[]> createRows() {
		List<Integer> colors = new ArrayList<>(IntStream.range(0, COLOR_COUNT).boxed().toList());
		Collections.shuffle(colors, random);
		List<String> answers = WordList.getAnswers();
		Set<String> words = new HashSet<>();
		while (words.size() < ROW_COUNT)
			words.add(answers.get(random.nextInt(answers.size())));
		List<Tile[]> result = new ArrayList<>();
		for (String word : words) {
			Color color = Theme.getRoundColor(colors.get(result.size()));
			result.add(word.chars().mapToObj(c -> new Tile((char) c, color)).toArray(Tile[]::new));
		}
		return result;
	}

	List<String> getWords() {
		return rows.stream().map(row -> Arrays.stream(row).map(tile -> String.valueOf(tile.letter))
				.collect(Collectors.joining())).toList();
	}

	private void tick() {
		long now = System.nanoTime();
		// don't jump ahead after a pause, such as when the computer was asleep
		advance(Math.min(0.1, (now - lastNanos) / 1e9));
		lastNanos = now;
	}

	void advance(double seconds) {
		elapsed += seconds;
		boolean finished = elapsed >= duration;
		if (finished)
			startNextPhase();
		// nothing changes during a rest
		if (finished || phase != Phase.REST)
			repaint();
	}

	private void startNextPhase() {
		switch (phase) {
			case REST -> {
				trade = WordTrade.find(getWords(), used, random);
				if (trade == null)
					replaceRows();
				else
					pulse();
			}
			case PULSE -> slide();
			case SLIDE -> land();
			case REPLACE -> {
				oldRows = null;
				rest();
			}
		}
	}

	private void setPhase(Phase phase, double duration) {
		this.phase = phase;
		this.duration = duration;
		elapsed = 0;
	}

	private void rest() {
		setPhase(Phase.REST, random.nextDouble(MIN_REST, MAX_REST));
	}

	private void pulse() {
		Tile[] row = rows.get(trade.source());
		moving = trade.from().stream().map(column -> row[column]).toList();
		setPhase(Phase.PULSE, PULSE_TIME);
	}

	/** Move the letters. The ones under them were there all along, as far as anyone can tell. */
	private void slide() {
		Tile[] row = rows.get(trade.source());
		for (int column : trade.from()) {
			List<Color> colors = IntStream.range(0, COLOR_COUNT).mapToObj(Theme::getRoundColor)
					.filter(color -> !color.equals(row[column].color)).toList();
			row[column] = new Tile(trade.newSource().charAt(column), colors.get(random.nextInt(colors.size())));
		}
		setPhase(Phase.SLIDE, SLIDE_TIME + (moving.size() - 1) * SLIDE_DELAY);
	}

	private void land() {
		for (int i = 0; i < moving.size(); i++)
			rows.get(trade.target())[trade.to().get(i)] = moving.get(i);
		moving = List.of();
		used.addAll(getWords());
		rest();
	}

	/** Slide in new words, because the old ones can't trade any more letters. */
	private void replaceRows() {
		oldRows = rows;
		rows = createRows();
		used.clear();
		used.addAll(getWords());
		setPhase(Phase.REPLACE, REPLACE_TIME);
	}

	// ---- painting ----

	/** Return the length of several tiles and the gaps between them, relative to a tile. */
	private static double getLength(int count) {
		return count + (count - 1) * GAP;
	}

	private double getTileSize() {
		return Math.min(MAX_TILE_SIZE, Math.min(getHeight() / (getLength(ROW_COUNT) + 2 * MARGIN),
				getWidth() / (getLength(SparePartsPuzzle.WORD_LENGTH) + 2 * MARGIN)));
	}

	private Rectangle2D getBounds(int row, int column) {
		double size = getTileSize();
		double pitch = size * (1 + GAP);
		double left = (getWidth() - size * getLength(SparePartsPuzzle.WORD_LENGTH)) / 2;
		double top = (getHeight() - size * getLength(ROW_COUNT)) / 2;
		return new Rectangle2D.Double(left + column * pitch, top + row * pitch, size, size);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			// otherwise letters wobble as they grow
			g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			if (oldRows == null) {
				paintRows(g, rows, 0);
			} else {
				double distance = (getWidth() + getTileSize() * getLength(SparePartsPuzzle.WORD_LENGTH)) / 2;
				double t = ease(elapsed / duration);
				paintRows(g, oldRows, distance * t);
				paintRows(g, rows, distance * (t - 1));
			}
			// the last letter leaves last, so it's under the others
			for (int i = moving.size() - 1; i >= 0; i--)
				paintMoving(g, i);
			// dim the tiles by covering them with the background, because tiles that overlap can't be transparent
			Color background = Theme.BACKGROUND;
			g.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(),
					(int) Math.round(255 * (1 - OPACITY))));
			g.fillRect(0, 0, getWidth(), getHeight());
			if (phase == Phase.PULSE)
				paintReplaced(g);
		} finally {
			g.dispose();
		}
	}

	/** @param offset how far to the right the rows are, except that the middle row goes the other way. */
	private void paintRows(Graphics2D g, List<Tile[]> rows, double offset) {
		for (int row = 0; row < rows.size(); row++) {
			Tile[] tiles = rows.get(row);
			for (int column = 0; column < tiles.length; column++) {
				Rectangle2D r = getBounds(row, column);
				r.setRect(r.getX() + (row % 2 == 0 ? offset : -offset), r.getY(), r.getWidth(), r.getHeight());
				SparePartsBoard.paintTile(g, tiles[column].letter, r, tiles[column].color);
			}
		}
	}

	/** Return how far along the pulse is, from 0 to 1. Everything that pulses does it together. */
	private double getPulse() {
		return Math.pow(Math.sin(Math.min(1, elapsed / duration) * PULSE_COUNT * Math.PI), 2);
	}

	/** Blink a border around the tiles that are about to be covered. */
	private void paintReplaced(Graphics2D g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setComposite(AlphaComposite.SrcOver.derive((float) (BORDER_OPACITY * getPulse())));
		for (int column : trade.to()) {
			Rectangle2D r = getBounds(trade.target(), column);
			double width = r.getWidth() * BORDER;
			// halfway into the gap between tiles
			SparePartsBoard.paintOutline(g, new Rectangle2D.Double(r.getX() - width / 2, r.getY() - width / 2,
					r.getWidth() + width, r.getHeight() + width), Theme.TEXT, (float) width);
		}
		g.dispose();
	}

	/** Paint a letter that's about to move, or that's between two words. */
	private void paintMoving(Graphics2D g, int index) {
		Rectangle2D start = getBounds(trade.source(), trade.from().get(index));
		Rectangle2D end = getBounds(trade.target(), trade.to().get(index));
		double t = 0;
		double lift;
		if (phase == Phase.PULSE) {
			lift = getPulse();
		} else {
			t = ease((elapsed - index * SLIDE_DELAY) / SLIDE_TIME);
			lift = Math.sin(t * Math.PI);
		}
		double size = start.getWidth() * (1 + GROWTH * lift);
		double grown = (size - start.getWidth()) / 2;
		Rectangle2D r = new Rectangle2D.Double(start.getX() + (end.getX() - start.getX()) * t - grown,
				start.getY() + (end.getY() - start.getY()) * t - grown, size, size);
		g.setColor(new Color(0, 0, 0, (int) (28 * lift)));
		for (int i = SHADOW; i > 0; i--)
			g.fill(new RoundRectangle2D.Double(r.getX() - i, r.getY() - i, size + 2 * i, size + 2 * i, 8 + 2 * i, 8 + 2 * i));
		Tile tile = moving.get(index);
		SparePartsBoard.paintTile(g, tile.letter, r, tile.color);
	}

	/** Speed up at the start and slow down at the end. */
	private static double ease(double value) {
		double t = Math.clamp(value, 0.0, 1.0);
		return t * t * (3 - 2 * t);
	}
}
