package com.pump.spareparts;

import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import com.pump.rollover.FlatButton;
import com.pump.rollover.Theme;

/** What the player sees when the app opens: a button that starts each level, above words that trade letters. */
class SparePartsStartPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	private final SolvedPuzzles solvedPuzzles;
	private final List<LevelButton> levelButtons = new ArrayList<>();
	private final JLabel dayLabel = createLabel(22);
	private final JButton todayButton = new FlatButton("Today", 20, 130, 48);
	private final JButton olderButton;
	/** Describes the level that the mouse is over, or asks the player to pick one. */
	private final JLabel levelLabel = createLabel(18);

	/**
	 * @param solvedPuzzles says which levels to put a checkmark on.
	 * @param startGame is told which level to play.
	 * @param showToday goes back to today's puzzles.
	 * @param showOlder lets the player pick another day.
	 * @param showRules explains how to play.
	 * @param showAbout shows the credits.
	 */
	SparePartsStartPanel(SolvedPuzzles solvedPuzzles, Consumer<Level> startGame, Runnable showToday,
			Runnable showOlder, Runnable showRules, Runnable showAbout) {
		super(new GridBagLayout());
		this.solvedPuzzles = solvedPuzzles;
		setBackground(Theme.BACKGROUND);
		JPanel controls = new JPanel(new GridBagLayout());
		controls.setOpaque(false);
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		// labels as wide as the buttons, because the font can be a little wider than Swing expects
		c.fill = GridBagConstraints.HORIZONTAL;

		JLabel title = new JLabel("Spare Parts", SwingConstants.CENTER);
		title.setFont(Theme.displayFont(64));
		title.setForeground(Theme.TEXT);
		c.insets = new Insets(0, 0, 10, 0);
		controls.add(title, c);

		c.insets = new Insets(0, 0, 0, 0);
		controls.add(dayLabel, c);

		levelLabel.setForeground(Theme.DIM_TEXT);
		c.insets = new Insets(0, 0, 14, 0);
		controls.add(levelLabel, c);

		c.fill = GridBagConstraints.NONE;
		c.insets = new Insets(0, 0, 10, 0);
		for (Level level : Level.values()) {
			LevelButton button = new LevelButton(level);
			levelButtons.add(button);
			button.addActionListener(e -> startGame.accept(level));
			button.addChangeListener(e -> describeLevel());
			controls.add(button, c);
		}

		describeLevel();

		todayButton.addActionListener(e -> showToday.run());
		c.insets = new Insets(4, 0, 0, 0);
		controls.add(todayButton, c);

		olderButton = new LinkButton("Older Puzzles", showOlder);
		JPanel links = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 0));
		links.setOpaque(false);
		links.add(olderButton);
		links.add(new LinkButton("How to Play", showRules));
		links.add(new LinkButton("About", showAbout));
		controls.add(links, c);

		GridBagConstraints c2 = new GridBagConstraints();
		c2.gridx = 0;
		c2.weightx = c2.weighty = 1;
		c2.insets = new Insets(16, 12, 20, 12);
		add(controls, c2);
		// the words go all the way to the sides
		c2.weighty = 0;
		c2.fill = GridBagConstraints.HORIZONTAL;
		c2.insets = new Insets(0, 0, 16, 0);
		add(new TradingWords(), c2);

		addComponentListener(new ComponentAdapter() {
			@Override
			public void componentHidden(ComponentEvent e) {
				// a button doesn't notice the mouse leaving once it's hidden
				levelButtons.forEach(button -> button.getModel().setRollover(false));
			}
		});
	}

	private void describeLevel() {
		levelLabel.setText(levelButtons.stream().filter(button -> button.getModel().isRollover()).findFirst()
				.map(button -> button.getLevel().getDescription()).orElse("Select a difficulty level"));
	}

	private static JLabel createLabel(int size) {
		JLabel label = new JLabel(" ", SwingConstants.CENTER);
		label.setFont(Theme.textFont(size));
		label.setForeground(Theme.TEXT);
		return label;
	}

	/** Show which day the levels are for. */
	void setDay(LocalDate day, LocalDate today) {
		boolean isToday = day.equals(today);
		dayLabel.setText((isToday ? "Today \u00b7 " : "") + DailyPuzzles.format(day));
		todayButton.setVisible(!isToday);
		for (LevelButton button : levelButtons)
			button.setSolved(solvedPuzzles.isSolved(button.getLevel(), day));
		olderButton.setEnabled(today.isAfter(DailyPuzzles.FIRST_DAY));
	}
}
