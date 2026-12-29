package com.pump.spareparts;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import javax.swing.JButton;

import com.pump.rollover.Theme;

/** A button that looks like a link on a web page. */
class LinkButton extends JButton {
	private static final long serialVersionUID = 1L;

	private static final Color COLOR = new Color(0x6CB6FF);

	LinkButton(String text, Runnable action) {
		super(text);
		setFont(Theme.textFont(19));
		setForeground(COLOR);
		setContentAreaFilled(false);
		setBorderPainted(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		setPreferredSize(new Dimension(getFontMetrics(getFont()).stringWidth(text) + 4, 32));
		setMinimumSize(getPreferredSize());
		addActionListener(e -> action.run());
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			boolean pressed = getModel().isArmed() && getModel().isPressed();
			g.setColor(!isEnabled() ? Theme.DIM_TEXT : pressed ? getForeground().darker() : getForeground());
			g.setFont(getFont());
			Theme.paintCentered(g, getText(), new Rectangle2D.Double(0, 0, getWidth(), getHeight()));
			double width = g.getFontMetrics().getStringBounds(getText(), g).getWidth();
			g.fill(new Rectangle2D.Double((getWidth() - width) / 2, 25, width, 1));
		} finally {
			g.dispose();
		}
	}
}
