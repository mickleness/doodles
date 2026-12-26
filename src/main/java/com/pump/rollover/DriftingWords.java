package com.pump.rollover;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

import com.pump.words.WordList;

/**
 * A slanted background of random words. Every other row drifts to the right, and the
 * rows between them drift to the left.
 */
class DriftingWords {
	private static final double ANGLE = Math.toRadians(-10);
	private static final float OPACITY = 0.4f;
	private static final int TILE_SIZE = 36;
	private static final int TILE_GAP = 4;
	private static final int WORD_GAP = 26;
	private static final int ROW_GAP = 14;
	/** In pixels per second. */
	private static final double MIN_SPEED = 16;
	private static final double MAX_SPEED = 30;

	private static final int WORD_WIDTH = RolloverGame.WORD_LENGTH * (TILE_SIZE + TILE_GAP) - TILE_GAP;
	/** The distance from the start of one word to the start of the next. */
	private static final int WORD_PITCH = WORD_WIDTH + WORD_GAP;
	private static final int ROW_PITCH = TILE_SIZE + ROW_GAP;
	/** Words are painted in advance at this scale, so they're sharp on high resolution screens. */
	private static final int IMAGE_SCALE = 2;

	/** A word that is ready to paint. */
	record Word(String text, Color color, BufferedImage image) {
	}

	class Row {
		final Deque<Word> words = new ArrayDeque<>();
		/** Positive to drift to the right. */
		final double velocity;
		/** The left edge of the first word. */
		double x = -random.nextDouble() * WORD_PITCH;

		Row(boolean right) {
			double speed = MIN_SPEED + random.nextDouble() * (MAX_SPEED - MIN_SPEED);
			velocity = right ? speed : -speed;
		}

		/** Add and remove words so they cover a width. */
		private void fill(double width) {
			while (x > 0) {
				words.addFirst(createWord(words.peekFirst()));
				x -= WORD_PITCH;
			}
			while (x < -WORD_PITCH && !words.isEmpty()) {
				words.removeFirst();
				x += WORD_PITCH;
			}
			while (x + words.size() * WORD_PITCH < width)
				words.addLast(createWord(words.peekLast()));
			while (x + (words.size() - 1) * WORD_PITCH > width)
				words.removeLast();
		}
	}

	private final Random random = new Random();
	final List<Row> rows = new ArrayList<>();

	/** Move every row by as much as it does in a period of time. */
	void advance(double seconds) {
		for (Row row : rows)
			row.x += row.velocity * seconds;
	}

	/** Create a random word that isn't the same color as the word it's next to. */
	private Word createWord(Word neighbor) {
		List<Color> colors = new ArrayList<>(Theme.ROUND_COLORS);
		if (neighbor != null)
			colors.remove(neighbor.color);
		Color color = colors.get(random.nextInt(colors.size()));
		List<String> words = WordList.getAnswers();
		String text = words.get(random.nextInt(words.size()));
		return new Word(text, color, createImage(text, color));
	}

	private static BufferedImage createImage(String text, Color color) {
		BufferedImage image = new BufferedImage(WORD_WIDTH * IMAGE_SCALE, TILE_SIZE * IMAGE_SCALE,
				BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = image.createGraphics();
		Theme.antialias(g);
		g.scale(IMAGE_SCALE, IMAGE_SCALE);
		g.setFont(Theme.letterFont(TILE_SIZE * 0.8));
		for (int i = 0; i < text.length(); i++) {
			Rectangle2D r = new Rectangle2D.Double(i * (TILE_SIZE + TILE_GAP), 0, TILE_SIZE, TILE_SIZE);
			g.setColor(color);
			g.fill(new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 6, 6));
			g.setColor(Theme.getContrastingColor(color));
			Theme.paintCentered(g, text.substring(i, i + 1), r);
		}
		g.dispose();
		return image;
	}

	void paint(Graphics2D g0, int width, int height) {
		// how much of the slanted rows it takes to cover the corners
		double sin = Math.abs(Math.sin(ANGLE));
		double cos = Math.cos(ANGLE);
		double rowWidth = width * cos + height * sin;
		double totalHeight = width * sin + height * cos;
		while (rows.size() * ROW_PITCH < totalHeight)
			rows.add(new Row(rows.size() % 2 == 0));

		Graphics2D g = (Graphics2D) g0.create();
		g.setComposite(AlphaComposite.SrcOver.derive(OPACITY));
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.translate(width / 2.0, height / 2.0);
		g.rotate(ANGLE);
		g.translate(-rowWidth / 2, -totalHeight / 2);
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			row.fill(rowWidth);
			Graphics2D g2 = (Graphics2D) g.create();
			g2.translate(row.x, i * ROW_PITCH);
			for (Word word : row.words) {
				g2.drawImage(word.image, 0, 0, WORD_WIDTH, TILE_SIZE, null);
				g2.translate(WORD_PITCH, 0);
			}
			g2.dispose();
		}
		g.dispose();
	}
}
