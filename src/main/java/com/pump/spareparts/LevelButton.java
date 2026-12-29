package com.pump.spareparts;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JButton;

import com.pump.rollover.Theme;

/** Starts a level. The start panel shows the level's description when the mouse is over this. */
class LevelButton extends JButton {
	private static final long serialVersionUID = 1L;

	private final Level level;

	private boolean solved;

	LevelButton(Level level) {
		super(level.getTitle());
		this.level = level;
		Color color = level.getColor();
		setBackground(color);
		setForeground(Theme.getContrastingColor(color));
		setPreferredSize(new Dimension(240, 48));
		setMinimumSize(getPreferredSize());
		setContentAreaFilled(false);
		setBorderPainted(false);
		setSolved(false);
	}

	Level getLevel() {
		return level;
	}

	/** Show whether the player solved this level's puzzle for the day. */
	void setSolved(boolean solved) {
		this.solved = solved;
		getAccessibleContext().setAccessibleDescription(level.getDescription() + (solved ? ". Solved" : ""));
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			boolean pressed = getModel().isArmed() && getModel().isPressed();
			g.setColor(pressed ? getBackground().darker() : getBackground());
			g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 10, 10));
			g.setColor(getForeground());
			g.setFont(Theme.displayFont(26));
			Theme.paintCentered(g, level.getTitle(), new Rectangle2D.Double(0, 0, getWidth(), getHeight()));
			if (solved)
				SparePartsBoard.paintCheckMark(g, getWidth() - 26, getHeight() / 2.0, 23);
		} finally {
			g.dispose();
		}
	}
}
