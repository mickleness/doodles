package com.pump.rollover;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JButton;

/** A button that looks like the keys of the on-screen keyboard. */
public class FlatButton extends JButton {
	private static final long serialVersionUID = 1L;

	public FlatButton(String text, int fontSize, int width, int height) {
		super(text);
		setFont(Theme.displayFont(fontSize));
		setBackground(Theme.KEY);
		setForeground(Theme.TEXT);
		setPreferredSize(new Dimension(width, height));
		setMinimumSize(getPreferredSize());
		setContentAreaFilled(false);
		setBorderPainted(false);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			boolean pressed = getModel().isArmed() && getModel().isPressed();
			Color fill = pressed ? getBackground().darker() : getBackground();
			g.setColor(isEnabled() ? fill : Theme.ABSENT);
			g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 8, 8));
			g.setColor(isEnabled() ? getForeground() : Theme.DIM_TEXT);
			g.setFont(getFont());
			Theme.paintCentered(g, getText(), new Rectangle2D.Double(0, 0, getWidth(), getHeight()));
		} finally {
			g.dispose();
		}
	}
}
