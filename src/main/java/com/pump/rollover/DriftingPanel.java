package com.pump.rollover;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;

import javax.swing.JPanel;
import javax.swing.Timer;

/** A screen with drifting words in the background. Whatever is added to it is centered. */
class DriftingPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	private final DriftingWords background = new DriftingWords();
	private long lastNanos;
	private final Timer timer = new Timer(20, e -> tick());

	DriftingPanel() {
		super(new GridBagLayout());
		setBackground(Theme.BACKGROUND);
	}

	/** Start the background moving. */
	void start() {
		lastNanos = System.nanoTime();
		timer.start();
	}

	void stop() {
		timer.stop();
	}

	private void tick() {
		long now = System.nanoTime();
		// don't jump ahead after a pause, such as when the computer was asleep
		background.advance(Math.min(0.1, (now - lastNanos) / 1_000_000_000.0));
		lastNanos = now;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		background.paint((Graphics2D) g, getWidth(), getHeight());
	}
}
