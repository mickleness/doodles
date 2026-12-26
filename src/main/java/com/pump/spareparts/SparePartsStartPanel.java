package com.pump.spareparts;

import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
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

/** What the player sees when the app opens: a button that starts each level. */
class SparePartsStartPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	private final SolvedPuzzles solvedPuzzles;
	private final List<LevelButton> levelButtons = new ArrayList<>();
	private final JLabel dayLabel = createLabel(22);
	private final JButton todayButton = new FlatButton("Today", 20, 130, 48);
	private final JButton olderButton = new FlatButton("Older Puzzles", 20, 180, 48);

	/**
	 * @param solvedPuzzles says which levels to put a checkmark on.
	 * @param startGame is told which level to play.
	 * @param showToday goes back to today's puzzles.
	 * @param showOlder lets the player pick another day.
	 */
	SparePartsStartPanel(SolvedPuzzles solvedPuzzles, Consumer<Level> startGame, Runnable showToday,
			Runnable showOlder) {
		super(new GridBagLayout());
		this.solvedPuzzles = solvedPuzzles;
		setBackground(Theme.BACKGROUND);
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		// labels as wide as the buttons, because the font can be a little wider than Swing expects
		c.fill = GridBagConstraints.HORIZONTAL;

		JLabel title = new JLabel("Spare Parts", SwingConstants.CENTER);
		title.setFont(Theme.displayFont(64));
		title.setForeground(Theme.TEXT);
		c.insets = new Insets(0, 0, 12, 0);
		add(title, c);

		c.insets = new Insets(0, 0, 4, 0);
		add(dayLabel, c);

		JLabel prompt = createLabel(18);
		prompt.setText("Select a difficulty level");
		prompt.setForeground(Theme.DIM_TEXT);
		c.insets = new Insets(0, 0, 18, 0);
		add(prompt, c);

		c.insets = new Insets(0, 0, 14, 0);
		for (Level level : Level.values()) {
			LevelButton button = new LevelButton(level);
			levelButtons.add(button);
			button.addActionListener(e -> startGame.accept(level));
			add(button, c);
		}

		JPanel days = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
		days.setOpaque(false);
		days.add(todayButton);
		days.add(olderButton);
		todayButton.addActionListener(e -> showToday.run());
		olderButton.addActionListener(e -> showOlder.run());
		c.insets = new Insets(4, 0, 0, 0);
		add(days, c);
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
