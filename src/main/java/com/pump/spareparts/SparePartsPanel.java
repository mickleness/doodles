package com.pump.spareparts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.time.LocalDate;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import com.pump.rollover.FlatButton;
import com.pump.rollover.Theme;
import com.pump.spareparts.SparePartsGame.Move;

/** Everything in the window: the title, the board, a message and the buttons. */
class SparePartsPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	private static final String INSTRUCTIONS = "Use every letter to make three new words";
	/** For when the player doesn't know the starting word. */
	private static final String START_INSTRUCTIONS = "Take one word apart to change the other three";

	private final Random random = new Random();
	private final BiConsumer<Level, LocalDate> onSolved;
	private SparePartsGame game;
	/** The day this puzzle is for. */
	private LocalDate day;
	/**
	 * The puzzles the player has seen, so they can come back to one without losing their
	 * progress. This uses identity because two levels might have the same puzzle.
	 */
	private final Map<SparePartsPuzzle, SparePartsGame> games = new IdentityHashMap<>();

	private final JLabel subtitle = createLabel(18, Theme.DIM_TEXT);
	private final JLabel message = createLabel(20, Theme.TEXT);
	private final SparePartsBoard board = new SparePartsBoard(this::letterMoved);
	private final Confetti confetti = new Confetti(this);
	private final HintMenu hintMenu = new HintMenu(this::hintClicked);
	/** The hint the player is picking a letter for, or null. */
	private Hint pendingHint;
	private final JButton resetButton = new FlatButton("Reset", 22, 130, 48);
	private final JButton hintsButton = new FlatButton("Hints", 22, 130, 48);
	/** This only shows after the puzzle is finished. */
	private final JButton moreButton = new FlatButton("More Puzzles", 22, 180, 48);

	/**
	 * @param onSolved is told the level and day of each puzzle the player solves.
	 * @param showMore lets the player pick another puzzle.
	 */
	SparePartsPanel(Level level, LocalDate day, SparePartsPuzzle puzzle, BiConsumer<Level, LocalDate> onSolved,
			Runnable showMore) {
		super(new BorderLayout(0, 14));
		this.onSolved = onSolved;
		setBackground(Theme.BACKGROUND);
		setBorder(BorderFactory.createEmptyBorder(16, 16, 22, 16));

		JLabel title = createLabel(42, Theme.TEXT);
		title.setFont(Theme.displayFont(42));
		title.setText("Spare Parts");
		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.add(title, BorderLayout.CENTER);
		header.add(subtitle, BorderLayout.SOUTH);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
		buttons.setOpaque(false);
		buttons.add(resetButton);
		buttons.add(hintsButton);
		buttons.add(moreButton);
		JPanel footer = new JPanel(new BorderLayout(0, 14));
		footer.setOpaque(false);
		footer.add(message, BorderLayout.NORTH);
		footer.add(buttons, BorderLayout.SOUTH);

		add(header, BorderLayout.NORTH);
		add(board, BorderLayout.CENTER);
		add(footer, BorderLayout.SOUTH);

		hintsButton.addActionListener(e -> hintsClicked());
		resetButton.addActionListener(e -> clear());
		moreButton.addActionListener(e -> showMore.run());
		moreButton.setBackground(SparePartsBoard.NEW_WORD_COLOR);
		moreButton.setForeground(Theme.getContrastingColor(SparePartsBoard.NEW_WORD_COLOR));
		showPuzzle(level, day, puzzle);
	}

	private static JLabel createLabel(int size, Color color) {
		JLabel label = new JLabel(" ", SwingConstants.CENTER);
		label.setFont(Theme.textFont(size));
		label.setForeground(color);
		return label;
	}

	SparePartsGame getGame() {
		return game;
	}

	/** Show the puzzle for a day, the way the player left it. If they finished it, this starts it over. */
	void showPuzzle(Level level, LocalDate newDay, SparePartsPuzzle puzzle) {
		day = newDay;
		game = games.get(puzzle);
		if (game == null || game.isFinished()) {
			game = new SparePartsGame(puzzle, level, random);
			games.put(puzzle, game);
		}
		pendingHint = null;
		confetti.stop();
		hintMenu.setVisible(false);
		board.stopPicking();
		board.setGame(game);
		subtitle.setText(level.getTitle() + " \u00b7 " + DailyPuzzles.format(day));
		refresh(Move.ALLOWED);
	}

	/** Stop anything that's in progress, because the player is leaving. The letters stay where they are. */
	void pause() {
		confetti.stop();
		hintMenu.setVisible(false);
		board.cancelMove();
		setPendingHint(null);
	}

	/** Take the letters off of the words. If the puzzle is finished, start it over with every hint available. */
	void clear() {
		if (game.isFinished()) {
			showPuzzle(game.getLevel(), day, game.getPuzzle());
			return;
		}
		game.clear();
		board.cancelMove();
		setPendingHint(null);
	}

	/** Give up on this puzzle. */
	void showSolution() {
		game.showSolution();
		board.cancelMove();
		setPendingHint(null);
	}

	/** Show the hints. While the player is picking a letter, this cancels that instead. */
	private void hintsClicked() {
		if (pendingHint != null)
			setPendingHint(null);
		else
			hintMenu.open(hintsButton);
	}

	HintMenu getHintMenu() {
		return hintMenu;
	}

	/** Use a hint, or start picking a letter for it. */
	private void hintClicked(Hint hint) {
		board.cancelMove();
		if (hint.needsLetter()) {
			setPendingHint(hint);
			return;
		}
		boolean wasShown = game.isStartingWordShown();
		game.use(hint);
		setPendingHint(null);
		if (hint == Hint.CHECK_PUZZLE) {
			board.startBlinking();
			if (!game.isFinished())
				message.setText((wasShown || !game.isStartingWordShown() ? "" : "Right starting word! ") + getCheckMessage());
		}
	}

	/** Say how many whole words are right, so the marks under letters aren't mistaken for that. */
	private String getCheckMessage() {
		if (!game.isStartingWordShown())
			return "That's the wrong word to take apart";
		long count = IntStream.range(0, game.getRowCount()).filter(game::isRowLocked).count();
		return count == 0 ? "No words are right yet" : count == 1 ? "1 word is right" : count + " words are right";
	}

	private void setPendingHint(Hint hint) {
		pendingHint = hint;
		if (hint == null)
			board.stopPicking();
		else
			board.startPicking(letter -> game.isAvailable(hint, letter), this::letterPicked);
		refresh(Move.ALLOWED);
	}

	private void letterPicked(int letter) {
		Hint hint = pendingHint;
		if (letter != -1)
			game.use(hint, letter);
		setPendingHint(null);
		if (letter != -1 && hint == Hint.FIND_ROW && game.getCell(letter) != null) {
			// nothing moved, so say why
			board.startConfirming(game.getCell(letter).row());
			message.setText(game.getPuzzle().source().toUpperCase().charAt(letter) + " is already on the right word");
		}
		celebrateIfSolved();
	}

	private void letterMoved(Move move) {
		refresh(move);
		celebrateIfSolved();
	}

	/** Letters can't move once a puzzle is solved, so this only happens once for each puzzle. */
	private void celebrateIfSolved() {
		if (!game.isSolved())
			return;
		onSolved.accept(game.getLevel(), day);
		confetti.start();
	}

	Confetti getConfetti() {
		return confetti;
	}

	/** Paint the confetti in front of everything else. */
	@Override
	protected void paintChildren(Graphics g) {
		super.paintChildren(g);
		confetti.paint(g);
	}

	private void refresh(Move move) {
		boolean solved = game.isSolved() && !game.isSolutionShown();
		message.setText(getMessage(move));
		message.setForeground(solved ? SparePartsBoard.NEW_WORD_COLOR : Theme.TEXT);
		hintMenu.refresh(game);
		hintsButton.setText(pendingHint == null ? "Hints" : "Cancel");
		hintsButton.setEnabled(!game.isFinished());
		resetButton.setEnabled(game.canClear() || game.isFinished());
		moreButton.setVisible(game.isFinished());
		board.repaint();
	}

	private String getMessage(Move move) {
		if (game.isSolutionShown())
			return "Here's the solution";
		if (pendingHint != null)
			return pendingHint == Hint.FIND_ROW ? "Click a letter to find its word" : "Click a letter to place it";
		if (move == Move.LOCKED)
			return "That's already right, so it's locked";
		if (move == Move.OTHER_SOURCE)
			return "To take apart another word, click Reset first";
		if (move == Move.SAME_LETTER)
			return "That letter is already there";
		if (move == Move.ROW_FULL)
			return "A word can't have more than 2 new letters";
		if (game.isSolved())
			// the board already says "Good Job!", and a space keeps the label's height
			return game.isAnyHintUsed() ? " " : "Solved without any hints!";
		if (board.isLetterSelected())
			return "Now click where it goes";
		for (int row = 0; row < game.getRowCount(); row++) {
			if (row == game.getSourceRow())
				continue;
			// a word with 1 new letter might be waiting for another one
			boolean finished = game.isEveryLetterPlaced()
					|| game.getPlacedCount(row) == SparePartsPuzzle.MAX_REPLACEMENTS;
			if (finished && !game.isNewWord(row))
				return game.getText(row).toUpperCase() + " isn't a word";
		}
		return game.isStartingWordShown() ? INSTRUCTIONS : START_INSTRUCTIONS;
	}
}
