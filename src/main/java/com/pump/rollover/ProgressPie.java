package com.pump.rollover;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/** A pie chart of how many words are solved, with one wedge in the color of each round. */
class ProgressPie extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int ANIMATION_MILLIS = 700;

	private int solvedCount;
	/** The number of words the pie currently shows, which catches up to solvedCount. */
	private double shownCount;
	private double startCount;
	private long startNanos;
	private final Timer timer = new Timer(12, e -> tick());

	ProgressPie(int size) {
		setPreferredSize(new Dimension(size, size));
		setMinimumSize(getPreferredSize());
	}

	/** @param animate whether the pie sweeps to its new value or jumps to it. */
	void setSolvedCount(int solvedCount, boolean animate) {
		if (animate && solvedCount == this.solvedCount)
			return;
		this.solvedCount = solvedCount;
		if (animate) {
			startCount = shownCount;
			startNanos = System.nanoTime();
			timer.start();
		} else {
			timer.stop();
			shownCount = solvedCount;
		}
		repaint();
	}

	private void tick() {
		double t = Math.min(1, (System.nanoTime() - startNanos) / 1_000_000.0 / ANIMATION_MILLIS);
		// ease in and out
		shownCount = startCount + (solvedCount - startCount) * t * t * (3 - 2 * t);
		if (t >= 1)
			timer.stop();
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			double size = Math.min(getWidth(), getHeight()) - 2;
			Rectangle2D r = new Rectangle2D.Double((getWidth() - size) / 2, (getHeight() - size) / 2, size, size);
			g.setColor(Theme.EMPTY_BORDER);
			g.fill(new Ellipse2D.Double(r.getX(), r.getY(), size, size));
			// one wedge per word, clockwise from the top
			double wedge = 360.0 / RolloverGame.WORD_COUNT;
			for (int i = 0; i < shownCount; i++) {
				g.setColor(Theme.getRoundColor(i));
				g.fill(new Arc2D.Double(r, 90 - i * wedge, -wedge * Math.min(1, shownCount - i), Arc2D.PIE));
			}
		} finally {
			g.dispose();
		}
	}
}
