package com.pump.rollover;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.geom.RoundRectangle2D;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * What the player sees after a game, in front of drifting words: all the words if they
 * won, or how many they solved if they lost, and a button to play again.
 */
class GameOverPanel extends DriftingPanel {
	private static final long serialVersionUID = 1L;

	private static final Color CARD = new Color(0x12, 0x12, 0x13, 235);

	private final JLabel title = createLabel(Theme.displayFont(40), Theme.TEXT);
	private final ProgressPie progress = new ProgressPie(150);
	private final SolvedWords solvedWords = new SolvedWords();
	private final JLabel solvedCount = createLabel(Theme.textFont(24), Theme.TEXT);
	private final JLabel detail = createLabel(Theme.textFont(19), Theme.DIM_TEXT);
	private final JButton playButton = new FlatButton("Play again", 22, 170, 46);

	GameOverPanel(Runnable playAgain) {
		playButton.setForeground(Color.black);
		playButton.addActionListener(e -> playAgain.run());

		JPanel card = new JPanel(new GridBagLayout()) {
			private static final long serialVersionUID = 1L;

			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = (Graphics2D) g0.create();
				Theme.antialias(g);
				RoundRectangle2D shape = new RoundRectangle2D.Double(1, 1, getWidth() - 2, getHeight() - 2, 24, 24);
				g.setColor(CARD);
				g.fill(shape);
				g.setColor(Theme.EMPTY_BORDER);
				g.setStroke(new BasicStroke(2));
				g.draw(shape);
				g.dispose();
			}
		};
		card.setOpaque(false);
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		// a label's preferred width can be slightly too narrow for its text
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(20, 36, 0, 36);
		// the last letter is wider than the font says it is
		title.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
		card.add(title, c);
		c.insets = new Insets(16, 36, 0, 36);
		card.add(progress, c);
		// this takes the place of the pie, so the window doesn't need room for both
		solvedWords.setVisible(false);
		card.add(solvedWords, c);
		card.add(solvedCount, c);
		c.insets = new Insets(8, 36, 0, 36);
		card.add(detail, c);
		c.fill = GridBagConstraints.NONE;
		c.insets = new Insets(22, 28, 26, 28);
		card.add(playButton, c);
		add(card);
	}

	private static JLabel createLabel(Font font, Color color) {
		JLabel label = new JLabel(" ", JLabel.CENTER);
		label.setFont(font);
		label.setForeground(color);
		return label;
	}

	/** Show the result of a game. */
	void setGame(RolloverGame game) {
		boolean won = game.getStatus() == RolloverGame.Status.WON;
		title.setText(won ? "You won!" : "Game over");
		solvedWords.setVisible(won);
		solvedWords.setWords(game.getSolvedWords());
		progress.setVisible(!won);
		progress.setSolvedCount(game.getSolvedCount(), false);
		solvedCount.setVisible(!won);
		solvedCount.setText(game.getSolvedCount() + "/" + RolloverGame.WORD_COUNT + " solved");
		detail.setText(won ? "Solved in " + game.getGuessCount() + " guesses" : "The word was " + game.getWord());
		playButton.setBackground(Theme.getRoundColor(game.getRound()));
		revalidate();
	}

	JButton getPlayButton() {
		return playButton;
	}
}
