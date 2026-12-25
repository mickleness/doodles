package com.pump.rollover;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

import javax.swing.JComponent;

/** Shows every word of a game as a row of tiles, in the color of the round it was solved in. */
class SolvedWords extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int TILE_SIZE = 38;
	private static final int TILE_GAP = 4;
	private static final int PITCH = TILE_SIZE + TILE_GAP;

	private List<String> words = List.of();

	SolvedWords() {
		setPreferredSize(new Dimension(RolloverGame.WORD_LENGTH * PITCH - TILE_GAP,
				RolloverGame.WORD_COUNT * PITCH - TILE_GAP));
		setMinimumSize(getPreferredSize());
	}

	/** @param words the words in the order they were solved. */
	void setWords(List<String> words) {
		this.words = List.copyOf(words);
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			g.setFont(Theme.letterFont(TILE_SIZE * 0.8));
			for (int round = 0; round < words.size(); round++) {
				Color color = Theme.getRoundColor(round);
				String word = words.get(round);
				for (int i = 0; i < word.length(); i++) {
					Rectangle2D r = new Rectangle2D.Double(i * PITCH, round * PITCH, TILE_SIZE, TILE_SIZE);
					g.setColor(color);
					g.fill(new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 6, 6));
					g.setColor(Theme.getContrastingColor(color));
					Theme.paintCentered(g, word.substring(i, i + 1), r);
				}
			}
		} finally {
			g.dispose();
		}
	}
}
