package com.pump.spareparts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import com.pump.rollover.FlatButton;
import com.pump.rollover.Theme;

/** Lets the player pick the day of an older puzzle. This shows one month at a time. */
class CalendarPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	private static final int CELL_SIZE = 48;
	/** A month can be spread over this many weeks. */
	private static final int WEEKS = 6;
	private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy");

	private final SolvedPuzzles solvedPuzzles;
	private final Consumer<LocalDate> onPick;
	private final JLabel monthLabel = createLabel("", 24, Theme.TEXT);
	private final JButton previousButton = new FlatButton("<", 22, CELL_SIZE, CELL_SIZE);
	private final JButton nextButton = new FlatButton(">", 22, CELL_SIZE, CELL_SIZE);
	/** One extra row is for the names of the days. */
	private final JPanel grid = new JPanel(new GridLayout(WEEKS + 1, 7, 6, 6));
	private YearMonth month;
	private LocalDate today;

	/**
	 * @param solvedPuzzles says which puzzles to mark.
	 * @param onPick is told which day to play.
	 * @param onBack is called if the player doesn't want to pick a day.
	 */
	CalendarPanel(SolvedPuzzles solvedPuzzles, Consumer<LocalDate> onPick, Runnable onBack) {
		super(new GridBagLayout());
		this.solvedPuzzles = solvedPuzzles;
		this.onPick = onPick;
		setBackground(Theme.BACKGROUND);
		grid.setOpaque(false);

		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.add(previousButton, BorderLayout.WEST);
		header.add(monthLabel, BorderLayout.CENTER);
		header.add(nextButton, BorderLayout.EAST);
		previousButton.getAccessibleContext().setAccessibleName("Previous month");
		nextButton.getAccessibleContext().setAccessibleName("Next month");
		previousButton.addActionListener(e -> showMonth(month.minusMonths(1)));
		nextButton.addActionListener(e -> showMonth(month.plusMonths(1)));
		JButton backButton = new FlatButton("Back", 22, 130, CELL_SIZE);
		backButton.addActionListener(e -> onBack.run());

		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(0, 0, 12, 0);
		add(header, c);
		c.fill = GridBagConstraints.NONE;
		add(grid, c);
		add(createLegend(), c);
		add(backButton, c);
	}

	/** Show the month of a day. */
	void open(LocalDate day, LocalDate newToday) {
		today = newToday;
		showMonth(YearMonth.from(day));
	}

	private void showMonth(YearMonth newMonth) {
		month = newMonth;
		monthLabel.setText(MONTH_FORMAT.format(month));
		previousButton.setEnabled(month.isAfter(YearMonth.from(DailyPuzzles.FIRST_DAY)));
		nextButton.setEnabled(month.isBefore(YearMonth.from(today)));

		grid.removeAll();
		DayOfWeek firstDayOfWeek = WeekFields.of(Locale.getDefault()).getFirstDayOfWeek();
		for (int i = 0; i < 7; i++)
			grid.add(createLabel(firstDayOfWeek.plus(i).getDisplayName(TextStyle.SHORT, Locale.getDefault()), 16,
					Theme.DIM_TEXT));
		int blanks = Math.floorMod(month.atDay(1).getDayOfWeek().getValue() - firstDayOfWeek.getValue(), 7);
		for (int i = 0; i < WEEKS * 7; i++) {
			int day = i - blanks + 1;
			grid.add(month.isValidDay(day) ? createDay(month.atDay(day)) : createLabel("", 16, Theme.DIM_TEXT));
		}
		revalidate();
		repaint();
	}

	/** Create a button for a day, or a label if that day doesn't have a puzzle yet. */
	private JComponent createDay(LocalDate day) {
		if (!DailyPuzzles.isAvailable(day, today))
			return createLabel(String.valueOf(day.getDayOfMonth()), 20, Theme.EMPTY_BORDER);
		Set<Level> solved = Arrays.stream(Level.values()).filter(level -> solvedPuzzles.isSolved(level, day))
				.collect(Collectors.toSet());
		JButton button = new DayButton(day, solved, day.equals(today), CELL_SIZE);
		button.addActionListener(e -> onPick.accept(day));
		return button;
	}

	/** Explain the colors of the dots. */
	private static JPanel createLegend() {
		JPanel legend = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 0));
		legend.setOpaque(false);
		for (Level level : Level.values()) {
			JLabel label = new JLabel(level.getTitle(), new LegendDot(level), SwingConstants.CENTER);
			label.setFont(Theme.textFont(16));
			label.setForeground(Theme.DIM_TEXT);
			legend.add(label);
		}
		return legend;
	}

	private record LegendDot(Level level) implements Icon {
		@Override
		public void paintIcon(Component c, Graphics g0, int x, int y) {
			Graphics2D g = (Graphics2D) g0.create();
			Theme.antialias(g);
			DayButton.paintDot(g, x + getIconWidth() / 2.0, y + getIconHeight() / 2.0, level, true);
			g.dispose();
		}

		@Override
		public int getIconWidth() {
			return (int) DayButton.DOT_SIZE;
		}

		@Override
		public int getIconHeight() {
			return (int) DayButton.DOT_SIZE;
		}
	}

	private static JLabel createLabel(String text, int size, Color color) {
		JLabel label = new JLabel(text, SwingConstants.CENTER);
		label.setFont(Theme.textFont(size));
		label.setForeground(color);
		if (size < 24)
			label.setPreferredSize(new Dimension(CELL_SIZE, CELL_SIZE));
		return label;
	}
}
