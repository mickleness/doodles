package com.pump.rollover;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.font.TextLayout;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * A message in a little box that slides in from the right, stays for a moment, and
 * then slides out to the left. It never gets in the way of the mouse.
 */
class Toast extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int SLIDE_MILLIS = 380;
	private static final int VISIBLE_MILLIS = 3000;
	private static final int HEIGHT = 52;
	private static final int PADDING = 18;
	/** The least space to leave between the box and each edge of the window. */
	private static final int MARGIN = 10;
	private static final double TEXT_SIZE = 19;
	private static final double WORD_SIZE = 17;
	private static final Color TEXT = new Color(0x2B2B2D);

	private String message = "";
	private Color color;
	private long startNanos;
	private final Timer timer = new Timer(12, e -> tick());

	Toast() {
		setVisible(false);
	}

	/** @param color the color of the box's outline. */
	void open(String message, Color color) {
		this.message = message;
		this.color = color;
		startNanos = System.nanoTime();
		setVisible(true);
		timer.start();
		repaint();
	}

	/** Hide immediately. */
	void close() {
		timer.stop();
		setVisible(false);
	}

	private double getElapsedMillis() {
		return (System.nanoTime() - startNanos) / 1_000_000.0;
	}

	private void tick() {
		if (getElapsedMillis() >= 2 * SLIDE_MILLIS + VISIBLE_MILLIS)
			close();
		repaint();
	}

	/** Return where the box is: 1 is off the right edge, 0 is centered, -1 is off the left edge. */
	static double getPosition(double elapsedMillis) {
		// slow down as it arrives, and speed up as it leaves
		double in = Math.clamp(elapsedMillis / SLIDE_MILLIS, 0.0, 1.0);
		double out = Math.clamp((elapsedMillis - SLIDE_MILLIS - VISIBLE_MILLIS) / SLIDE_MILLIS, 0.0, 1.0);
		return Math.pow(1 - in, 3) - out * out;
	}

	/** Let clicks through to whatever is underneath. */
	@Override
	public boolean contains(int x, int y) {
		return false;
	}

	private TextLayout createText(Graphics2D g, double scale) {
		return new TextLayout(Theme.emphasizeWords(message, Theme.textFont(TEXT_SIZE * scale),
				Theme.displayFont(WORD_SIZE * scale)).getIterator(), g.getFontRenderContext());
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			TextLayout text = createText(g, 1);
			double maxTextWidth = getWidth() - 2 * (MARGIN + PADDING);
			if (text.getAdvance() > maxTextWidth)
				text = createText(g, maxTextWidth / text.getAdvance());
			double width = text.getAdvance() + 2 * PADDING;
			double x = (getWidth() - width) / 2 + getPosition(getElapsedMillis()) * (getWidth() + width) / 2;
			g.translate(x, (getHeight() - HEIGHT) / 2.0);

			for (int i = 6; i > 0; i--) {
				g.setColor(new Color(0, 0, 0, 24));
				g.fill(new RoundRectangle2D.Double(-i, 3 - i, width + 2 * i, HEIGHT + 2 * i, 16 + 2 * i, 16 + 2 * i));
			}
			RoundRectangle2D box = new RoundRectangle2D.Double(0, 0, width, HEIGHT, 16, 16);
			g.setColor(Color.white);
			g.fill(box);
			g.setColor(color);
			g.setStroke(new BasicStroke(4));
			g.draw(box);
			g.setColor(TEXT);
			// center the capitals
			double capHeight = -new TextLayout("H", Theme.textFont(TEXT_SIZE), g.getFontRenderContext()).getBounds()
					.getY();
			text.draw(g, PADDING, (float) ((HEIGHT + capHeight) / 2));
		} finally {
			g.dispose();
		}
	}
}
