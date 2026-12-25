package com.pump.rollover;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.JComponent;

/**
 * An on-screen keyboard that also shows what is known about each letter.
 */
class KeyboardPanel extends JComponent {
	private static final long serialVersionUID = 1L;

	static final char ENTER = '\n';
	static final char DELETE = '\b';

	private static final String[] ROWS = { "QWERTYUIOP", "ASDFGHJKL", ENTER + "ZXCVBNM" + DELETE };

	private Map<Character, Mark> marks = Map.of();
	/** The color for letters that are in the word. */
	private Color color;

	KeyboardPanel(Consumer<Character> keyListener) {
		setPreferredSize(new Dimension(420, 156));
		setMinimumSize(new Dimension(300, 120));
		addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				getKeyBounds().forEach((key, bounds) -> {
					if (bounds.contains(e.getPoint()))
						keyListener.accept(key);
				});
			}
		});
	}

	/** @param color the color for letters that are in the word. */
	void setMarks(Map<Character, Mark> marks, Color color) {
		this.color = color;
		this.marks = Map.copyOf(marks);
		repaint();
	}

	private Map<Character, Rectangle2D> getKeyBounds() {
		Map<Character, Rectangle2D> map = new LinkedHashMap<>();
		double w = getWidth() / 10.0;
		double h = getHeight() / (double) ROWS.length;
		for (int row = 0; row < ROWS.length; row++) {
			// Enter and Delete are one and a half keys wide
			double x = row == 1 ? w / 2 : 0;
			for (char key : ROWS[row].toCharArray()) {
				double keyWidth = Character.isLetter(key) ? w : w * 1.5;
				map.put(key, new Rectangle2D.Double(x + 2, row * h + 2, keyWidth - 4, h - 4));
				x += keyWidth;
			}
		}
		return map;
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			getKeyBounds().forEach((key, r) -> {
				Mark mark = marks.get(key);
				RoundRectangle2D shape = new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(),
						8, 8);
				if (mark == null) {
					g.setColor(Theme.KEY);
					g.fill(shape);
					g.setColor(Theme.TEXT);
				} else {
					Theme.paintTile(g, shape, mark, color, null);
					g.setColor(mark == Mark.ABSENT ? Theme.DIM_TEXT : Theme.getLetterColor(mark, color));
				}
				g.setFont(Theme.keyFont(Character.isLetter(key) ? 32 : 20));
				String text = key == ENTER ? "ENTER" : key == DELETE ? "DEL" : key.toString();
				Theme.paintCentered(g, text, r);
			});
		} finally {
			g.dispose();
		}
	}
}
