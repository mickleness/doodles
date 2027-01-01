package com.pump.spareparts;

import java.awt.CardLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.pump.rollover.AboutDialog;
import com.pump.rollover.GameSite;
import com.pump.rollover.Logo;

/**
 * Spare Parts: a word game about moving the letters of one word on top of three others. See
 * {@link SparePartsPuzzle} for the rules.
 */
public class SparePartsApp extends JFrame {
	private static final long serialVersionUID = 1L;

	private static final String VERSION = "0.3";

	/** "cmudict-LICENSE.txt" has the whole notice. */
	private static final String ATTRIBUTION = """
			<p>Puzzles made with the<br><a href="https://github.com/cmusphinx/cmudict">CMU Pronouncing Dictionary</a>.<br>
			Copyright \u00a9 1993-2015<br>Carnegie Mellon University.</p>
			""";

	private static final String RULES = """
			Take one of the four words apart: move all of its letters onto the other three, to make three new words.
			Only one word works as the starting word.

			One word gets 1 letter and the other two get 2 letters each. The dots show how many each word gets.
			A letter can go in any position, but it has to cover a different letter.
			To move a letter, drag it. Or click it, and then click where it goes.
			To take a letter back, drag it off of the words. Or click it, and then click the starting word.
			A word turns blue when it's a real word, but it might not be the right one.
			Every level has a new puzzle each day, and you can go back to play the older ones.

			There are %d levels:
			%s

			You can use each hint once in each puzzle:
			%s""".formatted(Level.values().length,
			Arrays.stream(Level.values()).map(level -> formatRule(level.getTitle(), level.getDescription()))
					.collect(Collectors.joining("\n")),
			Arrays.stream(Hint.values()).map(hint -> formatRule(hint.getTitle(), hint.getDescription()))
					.collect(Collectors.joining("\n")));

	private static String formatRule(String title, String description) {
		return "  \u2022  " + title + ": " + description;
	}

	public static void main(String[] args) {
		// on Mac: these have to be set before any UI is created
		System.setProperty("apple.laf.useScreenMenuBar", "true");
		System.setProperty("apple.awt.application.name", "Spare Parts");
		SwingUtilities.invokeLater(() -> {
			try {
				UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			} catch (Exception e) {
				// the default look and feel is fine
			}
			new SparePartsApp(Clock.systemDefaultZone()).setVisible(true);
		});
	}

	private final Clock clock;
	private final DailyPuzzles puzzles = new DailyPuzzles();
	private final SolvedPuzzles solvedPuzzles = new SolvedPuzzles(
			Preferences.userNodeForPackage(SparePartsApp.class));
	private final CardLayout cards = new CardLayout();
	private final JPanel content = new JPanel(cards);
	private final SparePartsStartPanel startPanel = new SparePartsStartPanel(solvedPuzzles, this::startGame,
			this::showToday, this::showCalendar, this::showRules, this::showAbout);
	private final CalendarPanel calendarPanel = new CalendarPanel(solvedPuzzles, this::showDay, this::showStart);
	private final SparePartsPanel gamePanel;
	private final AboutDialog aboutDialog = new AboutDialog(this, GameSite.SPARE_PARTS, VERSION,
			Logo.createIcon(SparePartsApp.class, "icon.png", AboutDialog.LOGO_WIDTH), ATTRIBUTION);
	/** The older day the player picked, or null for today. */
	private LocalDate olderDay;
	/** The menu items that only work during a game. */
	private final List<JMenuItem> gameItems = new ArrayList<>();

	/** @param clock tells which day it is. */
	SparePartsApp(Clock clock) {
		super("Spare Parts");
		this.clock = clock;
		gamePanel = new SparePartsPanel(Level.EASY, getDay(), puzzles.get(Level.EASY, getDay()),
				solvedPuzzles::setSolved, this::showStart);
		content.add(startPanel, "start");
		content.add(calendarPanel, "calendar");
		content.add(gamePanel, "game");
		calendarPanel.open(getDay(), getToday());
		setContentPane(content);
		Logo.showAppIcon(this, SparePartsApp.class);
		setJMenuBar(createMenuBar());
		showStart();
		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		pack();
		setMinimumSize(getSize());
		setLocationRelativeTo(null);
		// the app might have been open since yesterday
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowActivated(WindowEvent e) {
				startPanel.setDay(getDay(), getToday());
			}
		});
	}

	/** Return today, or the first day if the computer's clock is set before that. */
	private LocalDate getToday() {
		LocalDate today = LocalDate.now(clock);
		return today.isBefore(DailyPuzzles.FIRST_DAY) ? DailyPuzzles.FIRST_DAY : today;
	}

	/** Return the day of the puzzles the player can start. */
	private LocalDate getDay() {
		return olderDay == null ? getToday() : olderDay;
	}

	/** Let the player pick a level. */
	private void showStart() {
		startPanel.setDay(getDay(), getToday());
		showScreen("start");
	}

	private void showToday() {
		olderDay = null;
		showStart();
	}

	private void showDay(LocalDate day) {
		olderDay = day.equals(getToday()) ? null : day;
		showStart();
	}

	private void showCalendar() {
		calendarPanel.open(getDay(), getToday());
		showScreen("calendar");
	}

	private void startGame(Level level) {
		LocalDate day = getDay();
		gamePanel.showPuzzle(level, day, puzzles.get(level, day));
		showScreen("game");
	}

	private void showScreen(String name) {
		boolean isGame = name.equals("game");
		if (!isGame)
			gamePanel.pause();
		cards.show(content, name);
		gameItems.forEach(item -> item.setEnabled(isGame));
	}

	private void showRules() {
		JOptionPane.showMessageDialog(this, RULES.strip(), "How to Play", JOptionPane.PLAIN_MESSAGE);
	}

	private void showAbout() {
		aboutDialog.show();
	}

	private JMenuBar createMenuBar() {
		JMenu menu = new JMenu("Game");
		addItem(menu, "Today's Puzzle", this::showToday);
		addItem(menu, "Older Puzzles", this::showCalendar);
		gameItems.add(addItem(menu, "Change Level", this::showStart));
		menu.addSeparator();
		gameItems.add(addItem(menu, "Show Solution", gamePanel::showSolution));
		addItem(menu, "How to Play", this::showRules);
		GameSite.SPARE_PARTS.addOtherGames(menu);
		aboutDialog.install(menu);
		JMenuBar bar = new JMenuBar();
		bar.add(menu);
		return bar;
	}

	private static JMenuItem addItem(JMenu menu, String text, Runnable action) {
		JMenuItem item = new JMenuItem(text);
		item.addActionListener(e -> action.run());
		menu.add(item);
		return item;
	}
}
