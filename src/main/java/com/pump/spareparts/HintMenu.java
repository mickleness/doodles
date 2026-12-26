package com.pump.spareparts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import com.pump.rollover.FlatButton;
import com.pump.rollover.Theme;

/** Pops up with the hints the player can use. */
class HintMenu extends JPopupMenu {
	private static final long serialVersionUID = 1L;

	private static final Color BACKGROUND = new Color(0x242426);
	/** Clicking the button that opens this also closes it, so wait this long before opening it again. */
	private static final long REOPEN_NANOS = 250_000_000;

	private static final int CHECK_MARK_SIZE = 22;

	/** One hint: its button, and a description that explains why if it's disabled. A used hint has a checkmark instead. */
	private static class Row extends JPanel {
		private static final long serialVersionUID = 1L;

		private boolean used;
		private final JButton button;
		private final JLabel description = new JLabel(" ", SwingConstants.CENTER);

		Row(Hint hint) {
			super(new BorderLayout(0, 4));
			setOpaque(false);
			button = new FlatButton(hint.getTitle(), 20, 330, 42) {
				private static final long serialVersionUID = 1L;

				@Override
				protected void paintComponent(Graphics g0) {
					super.paintComponent(g0);
					if (!used)
						return;
					Graphics2D g = (Graphics2D) g0.create();
					Theme.antialias(g);
					SparePartsBoard.paintCheckMark(g, getWidth() - 26, getHeight() / 2.0, CHECK_MARK_SIZE);
					g.dispose();
				}
			};
			description.setFont(Theme.textFont(15));
			description.setForeground(Theme.DIM_TEXT);
			add(button, BorderLayout.CENTER);
			add(description, BorderLayout.SOUTH);
		}

		void refresh(SparePartsGame game, Hint hint) {
			used = game.isUsed(hint);
			button.setEnabled(game.isAvailable(hint));
			String text = getDescription(game, hint);
			// the checkmark says this to everyone who can see it
			button.getAccessibleContext().setAccessibleDescription(text);
			description.setText(text);
			description.setVisible(!used);
		}
	}

	private final JPanel list = new JPanel(new GridBagLayout());
	private final Map<Hint, Row> rows = new EnumMap<>(Hint.class);
	private long closeNanos = System.nanoTime() - REOPEN_NANOS;

	/** @param onClick is told which hint the player wants. */
	HintMenu(Consumer<Hint> onClick) {
		setBackground(BACKGROUND);
		setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.KEY),
				BorderFactory.createEmptyBorder(12, 14, 14, 14)));
		setLayout(new BorderLayout(0, 12));
		JLabel heading = new JLabel("Need a nudge?", SwingConstants.CENTER);
		heading.setFont(Theme.textFont(20));
		heading.setForeground(Theme.TEXT);
		add(heading, BorderLayout.NORTH);

		list.setOpaque(false);
		for (Hint hint : Hint.values()) {
			Row row = new Row(hint);
			row.button.addActionListener(e -> {
				setVisible(false);
				onClick.accept(hint);
			});
			rows.put(hint, row);
		}
		add(list, BorderLayout.CENTER);

		addPopupMenuListener(new PopupMenuListener() {
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
				closeNanos = System.nanoTime();
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent e) {
			}
		});
	}

	/** Show which hints the player can use now. This leaves out the ones that the level already gave them. */
	void refresh(SparePartsGame game) {
		list.removeAll();
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		rows.forEach((hint, row) -> {
			row.refresh(game, hint);
			if (!game.getLevel().getGivenHints().contains(hint)) {
				list.add(row, c);
				c.insets = new Insets(12, 0, 0, 0);
			}
		});
	}

	private static String getDescription(SparePartsGame game, Hint hint) {
		if (game.isUsed(hint))
			return "Already used";
		if (hint == Hint.DOTS && !game.isStartingWordShown())
			return "Also reveals the starting word";
		if (game.isAvailable(hint))
			return hint.getDescription();
		if (hint.needsStartingWord() && !game.isStartingWordShown())
			return "Needs the starting word";
		if (hint == Hint.CHECK_PUZZLE)
			return "Place a letter first";
		return "Already revealed";
	}

	/** Open this above a button, unless clicking that button just closed it. */
	void open(JComponent button) {
		if (System.nanoTime() - closeNanos < REOPEN_NANOS)
			return;
		Dimension size = getPreferredSize();
		show(button, (button.getWidth() - size.width) / 2, -size.height - 8);
	}
}
