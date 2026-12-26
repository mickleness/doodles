package com.pump.spareparts;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import javax.swing.JButton;

import com.pump.rollover.Theme;

/** A day on the calendar. It has a dot for each level, which is filled in if the player solved that puzzle. */
class DayButton extends JButton {
	private static final long serialVersionUID = 1L;

	static final double DOT_SIZE = 8;
	private static final double DOT_PITCH = 13;
	private static final Color BACKGROUND = Theme.EMPTY_BORDER;

	private final Set<Level> solved;
	private final boolean today;

	DayButton(LocalDate day, Set<Level> solved, boolean today, int size) {
		super(String.valueOf(day.getDayOfMonth()));
		this.solved = solved;
		this.today = today;
		setPreferredSize(new Dimension(size, size));
		setContentAreaFilled(false);
		setBorderPainted(false);
		getAccessibleContext().setAccessibleName(DailyPuzzles.format(day));
		getAccessibleContext().setAccessibleDescription(solved.isEmpty() ? "Nothing solved"
				: "Solved: " + Arrays.stream(Level.values()).filter(solved::contains).map(Level::getTitle)
						.collect(Collectors.joining(", ")));
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			boolean pressed = getModel().isArmed() && getModel().isPressed();
			g.setColor(pressed ? BACKGROUND.darker() : BACKGROUND);
			g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 10, 10));
			if (today) {
				g.setColor(Theme.TEXT);
				g.setStroke(new BasicStroke(2));
				g.draw(new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 8, 8));
			}
			g.setColor(Theme.TEXT);
			g.setFont(Theme.displayFont(20));
			Theme.paintCentered(g, getText(), new Rectangle2D.Double(0, 5, getWidth(), 24));
			for (Level level : Level.values()) {
				double x = getWidth() / 2.0 + (level.ordinal() - (Level.values().length - 1) / 2.0) * DOT_PITCH;
				paintDot(g, x, getHeight() - 11, level, solved.contains(level));
			}
		} finally {
			g.dispose();
		}
	}

	static void paintDot(Graphics2D g, double centerX, double centerY, Level level, boolean filled) {
		if (filled) {
			g.setColor(level.getColor());
			g.fill(new Ellipse2D.Double(centerX - DOT_SIZE / 2, centerY - DOT_SIZE / 2, DOT_SIZE, DOT_SIZE));
		} else {
			g.setColor(Theme.KEY);
			g.setStroke(new BasicStroke(1));
			g.draw(new Ellipse2D.Double(centerX - DOT_SIZE / 2 + 0.5, centerY - DOT_SIZE / 2 + 0.5, DOT_SIZE - 1,
					DOT_SIZE - 1));
		}
	}
}
