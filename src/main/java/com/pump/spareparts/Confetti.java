package com.pump.spareparts;

import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javax.swing.JComponent;
import javax.swing.Timer;

import com.pump.rollover.Theme;

/** Confetti that bursts from both bottom corners of a component, and then falls. */
class Confetti {
	private static final int PIECE_COUNT = 160;
	private static final int COLOR_COUNT = 5;
	private static final double SECONDS = 4;
	/** How long the pieces take to fade out at the end. */
	private static final double FADE_SECONDS = 0.8;
	/** In pixels per second, per second. */
	private static final double GRAVITY = 620;

	/** Speeds are in pixels per second, and the angle and spin are in radians. */
	private record Piece(boolean left, double speedX, double speedY, double width, double height, double angle,
			double spin, double flip, int color) {
	}

	private final JComponent component;
	private final Random random = new Random();
	private final List<Piece> pieces = new ArrayList<>();
	private final Timer timer = new Timer(16, e -> tick());
	private long startNanos;

	/** @param component has to call {@link #paint(Graphics)} after it paints everything else. */
	Confetti(JComponent component) {
		this.component = component;
	}

	void start() {
		pieces.clear();
		for (int i = 0; i < PIECE_COUNT; i++) {
			boolean left = i % 2 == 0;
			// enough speed for the fastest pieces to nearly reach the top
			double speedY = -Math.sqrt(2 * GRAVITY * component.getHeight()) * random.nextDouble(0.45, 1);
			double speedX = component.getWidth() * random.nextDouble(0.02, 0.6) * (left ? 1 : -1);
			pieces.add(new Piece(left, speedX, speedY, random.nextDouble(7, 12), random.nextDouble(5, 9),
					random.nextDouble(2 * Math.PI), random.nextDouble(-6, 6), random.nextDouble(4, 11),
					i / 2 % COLOR_COUNT));
		}
		startNanos = System.nanoTime();
		timer.start();
		component.repaint();
	}

	void stop() {
		timer.stop();
		pieces.clear();
		component.repaint();
	}

	boolean isRunning() {
		return timer.isRunning();
	}

	private double getSeconds() {
		return (System.nanoTime() - startNanos) / 1e9;
	}

	private void tick() {
		if (getSeconds() >= SECONDS)
			stop();
		component.repaint();
	}

	void paint(Graphics g0) {
		if (pieces.isEmpty())
			return;
		double t = getSeconds();
		float alpha = (float) Math.clamp((SECONDS - t) / FADE_SECONDS, 0.0, 1.0);
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			g.setComposite(AlphaComposite.SrcOver.derive(alpha));
			for (Piece piece : pieces) {
				double x = (piece.left ? 0 : component.getWidth()) + piece.speedX * t;
				double y = component.getHeight() + piece.speedY * t + GRAVITY * t * t / 2;
				Graphics2D g2 = (Graphics2D) g.create();
				g2.translate(x, y);
				g2.rotate(piece.angle + piece.spin * t);
				// squash it, so it looks like it's tumbling
				g2.scale(1, Math.max(0.15, Math.abs(Math.cos(piece.flip * t))));
				g2.setColor(Theme.getRoundColor(piece.color));
				g2.fill(new Rectangle2D.Double(-piece.width / 2, -piece.height / 2, piece.width, piece.height));
				g2.dispose();
			}
		} finally {
			g.dispose();
		}
	}
}
