package com.pump.rollover;

import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;

/**
 * The progress, the board and a keyboard, from top to bottom. This handles input and
 * decides which animation plays when.
 */
public class RolloverPanel extends JPanel {
	private static final long serialVersionUID = 1L;

	/** The number of possible answers is only shown when it's less than this. */
	private static final int MAX_POSSIBLE_ANSWERS = 50;

	private final RolloverBoard board = new RolloverBoard();
	private final ProgressPie progress = new ProgressPie(40);
	private final JLabel solvedCount = createLabel(Theme.textFont(19), Theme.TEXT);
	private final KeyboardPanel keyboard = new KeyboardPanel(this::press);
	private final JLabel title = createLabel(Theme.displayFont(34), Theme.TEXT);
	private final HintDialog hintDialog = new HintDialog();
	/** Shows a hint. The button and the menu item share this, so they're enabled at the same times. */
	private final Action hintAction = new AbstractAction("Show Hint") {
		private static final long serialVersionUID = 1L;

		@Override
		public void actionPerformed(ActionEvent e) {
			showHint();
		}
	};
	private final JButton hintButton = new FlatButton("", 16, 108, 28);
	private final Random random = new Random();
	private final JLabel subtitle = createLabel(Theme.textFont(19), Theme.DIM_TEXT);
	private final JLabel possibleAnswers = createLabel(Theme.textFont(17), Theme.DIM_TEXT);
	private final Toast toast = new Toast();
	private final JLabel message = createLabel(Theme.textFont(17), Theme.TEXT);

	/** Keys pressed during an animation, which are handled once it finishes. */
	private final Deque<Character> pendingKeys = new ArrayDeque<>();
	private final StringBuilder typed = new StringBuilder();
	private RolloverGame game;
	private final Consumer<RolloverGame> gameOverListener;

	/** @param gameOverListener notified as soon as a game is won or lost. */
	public RolloverPanel(Consumer<RolloverGame> gameOverListener) {
		super(new GridBagLayout());
		this.gameOverListener = gameOverListener;
		setBackground(Theme.BACKGROUND);

		title.setText("Rollover");

		JPanel header = new JPanel(new GridBagLayout());
		header.setOpaque(false);
		// three columns, so the subtitle can extend under the progress pie
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = 0;
		c.anchor = GridBagConstraints.WEST;
		header.add(title, c);
		c.gridy = 1;
		c.gridwidth = 2;
		c.weightx = 1;
		// a label's preferred width can be slightly too narrow for its text
		c.fill = GridBagConstraints.HORIZONTAL;
		header.add(subtitle, c);
		c.gridy = 2;
		header.add(possibleAnswers, c);
		c.fill = GridBagConstraints.NONE;
		c.gridx = 1;
		c.gridy = 0;
		c.weightx = 0;
		c.anchor = GridBagConstraints.EAST;
		JPanel progressRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
		progressRow.setOpaque(false);
		solvedCount.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
		progressRow.add(progress);
		progressRow.add(solvedCount);
		header.add(progressRow, c);
		c.gridx = 2;
		c.gridy = 1;
		c.gridwidth = 1;
		c.gridheight = 2;
		c.insets = new Insets(6, 0, 0, 0);
		header.add(hintButton, c);
		hintButton.setFont(Theme.textFont(18));
		// keep typing in the game after a click
		hintButton.setFocusable(false);
		hintButton.setAction(hintAction);
		// there is no game yet
		hintAction.setEnabled(false);

		c = new GridBagConstraints();
		c.gridx = 0;
		c.gridy = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(12, 20, 4, 20);
		add(header, c);
		c.gridy = 1;
		c.fill = GridBagConstraints.BOTH;
		c.weighty = 1;
		c.insets = new Insets(0, 0, 0, 0);
		add(board, c);
		c.gridy = 2;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weighty = 0;
		message.setHorizontalAlignment(JLabel.CENTER);
		add(message, c);
		c.gridy = 3;
		c.insets = new Insets(6, 10, 14, 10);
		add(keyboard, c);
		// in front of the keyboard, but as wide as the window so it can slide past the edges
		c.insets = new Insets(0, 0, 0, 0);
		c.fill = GridBagConstraints.BOTH;
		add(toast, c, 0);

		setFocusable(true);
		addKeyListener(new KeyAdapter() {
			@Override
			public void keyPressed(KeyEvent e) {
				// the key that dismisses the dialog does nothing else
				if (hintDialog.dismiss())
					return;
				if (e.isMetaDown() || e.isControlDown() || e.isAltDown())
					return;
				int code = e.getKeyCode();
				if (code == KeyEvent.VK_ENTER)
					press(KeyboardPanel.ENTER);
				else if (code == KeyEvent.VK_BACK_SPACE || code == KeyEvent.VK_DELETE)
					press(KeyboardPanel.DELETE);
				else if (Character.toUpperCase(e.getKeyChar()) >= 'A' && Character.toUpperCase(e.getKeyChar()) <= 'Z')
					press(Character.toUpperCase(e.getKeyChar()));
			}
		});
		addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				requestFocusInWindow();
			}
		});
	}

	/** The toast overlaps the keyboard, so painting the keyboard has to repaint the toast. */
	@Override
	public boolean isOptimizedDrawingEnabled() {
		return false;
	}

	private static JLabel createLabel(Font font, Color color) {
		JLabel label = new JLabel(" ");
		label.setFont(font);
		label.setForeground(color);
		return label;
	}

	public void setGame(RolloverGame game) {
		this.game = game;
		pendingKeys.clear();
		hintDialog.close();
		toast.close();
		typed.setLength(0);
		board.setGame(game);
		message.setText(" ");
		progress.setSolvedCount(game.getSolvedCount(), false);
		showRound();
		updateStatus();
		requestFocusInWindow();
		printAnswer();
	}

	/** Update everything outside the board that depends on the round. */
	private void showRound() {
		Color color = Theme.getRoundColor(game.getRound());
		subtitle.setText("Round " + (game.getRound() + 1));
		keyboard.setMarks(game.getLetterMarks(), color);
		hintAction.setEnabled(canShowHint());
		showPossibleAnswers();
	}

	/** Show how many words the player has narrowed it down to, once there aren't many. */
	private void showPossibleAnswers() {
		String text = " ";
		if (game.getStatus() == RolloverGame.Status.PLAYING) {
			int count = WordList.getPossibleWords(game).size();
			if (count < MAX_POSSIBLE_ANSWERS)
				text = "Possible Answers: " + count;
		}
		possibleAnswers.setText(text);
	}

	/** For testing: remove this to play without spoilers. */
	private void printAnswer() {
		System.out.println("Round " + (game.getRound() + 1) + ": " + game.getWord());
	}

	Action getHintAction() {
		return hintAction;
	}

	/** Show a hint, unless there are no clues to base it on or the board is animating. */
	void showHint() {
		JRootPane rootPane = SwingUtilities.getRootPane(this);
		if (rootPane == null || board.isBusy() || hintDialog.isOpen() || !canShowHint())
			return;
		if (rootPane.getGlassPane() != hintDialog)
			rootPane.setGlassPane(hintDialog);
		hintDialog.open(HintDialog.createHint(game, random));
	}

	private boolean canShowHint() {
		return game != null && game.getStatus() == RolloverGame.Status.PLAYING && !game.getGuesses().isEmpty();
	}

	/** Handle a letter, {@link KeyboardPanel#ENTER} or {@link KeyboardPanel#DELETE}. */
	void press(char key) {
		if (game == null)
			return;
		if (board.isBusy()) {
			pendingKeys.add(key);
			return;
		}
		if (game.getStatus() != RolloverGame.Status.PLAYING)
			return;
		if (key == KeyboardPanel.ENTER) {
			submit();
		} else {
			if (key != KeyboardPanel.DELETE && typed.length() < RolloverGame.WORD_LENGTH)
				typed.append(key);
			else if (key == KeyboardPanel.DELETE && !typed.isEmpty())
				typed.setLength(typed.length() - 1);
			message.setText(" ");
			board.setTyped(typed.toString());
		}
	}

	private void submit() {
		String guess = typed.toString();
		if (guess.length() < RolloverGame.WORD_LENGTH || !WordList.isWord(guess)) {
			message.setText(guess.length() < RolloverGame.WORD_LENGTH ? "Not enough letters"
					: guess + " isn't in the word list. Try another word.");
			board.playSquash();
			return;
		}
		if (game.isGuessed(guess)) {
			message.setText("You already used this word, you cannot use it twice.");
			board.playSquash();
			return;
		}
		typed.setLength(0);
		message.setText(" ");
		game.guess(guess);
		if (game.getStatus() == RolloverGame.Status.SOLVED || game.getStatus() == RolloverGame.Status.WON)
			board.playSolved(this::guessRevealed);
		else
			board.playReveal(this::guessRevealed);
	}

	private void guessRevealed() {
		keyboard.setMarks(game.getLetterMarks(), Theme.getRoundColor(game.getRound()));
		updateStatus();
		if (game.getReplacedWord() != null)
			toast.open("I was thinking of " + game.getReplacedWord() + ", but that works too!",
					Theme.getRoundColor(game.getRound()));
		if (game.getStatus() == RolloverGame.Status.SOLVED) {
			message.setText("Solved!");
			board.playRoll(this::rollOver);
		} else {
			idle();
		}
	}

	private void rollOver() {
		game.rollOver();
		printAnswer();
		board.playRecolor(() -> {
			showRound();
			message.setText(" ");
			idle();
		});
	}

	/** Catch up on any keys that were pressed during an animation. */
	private void idle() {
		while (!pendingKeys.isEmpty() && !board.isBusy())
			press(pendingKeys.remove());
	}

	private void updateStatus() {
		hintAction.setEnabled(canShowHint());
		showPossibleAnswers();
		progress.setSolvedCount(game.getSolvedCount(), true);
		solvedCount.setText(game.getSolvedCount() + "/" + RolloverGame.WORD_COUNT + " solved");
		if (game.getStatus() == RolloverGame.Status.WON || game.getStatus() == RolloverGame.Status.LOST) {
			message.setText(game.getStatus() == RolloverGame.Status.WON ? "You won!"
					: "Game over! The word was " + game.getWord() + ".");
			gameOverListener.accept(game);
		}
	}
}
