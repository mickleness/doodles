package com.pump.rollover;

import java.awt.Color;

import javax.swing.JButton;

/** What the player sees when the app opens: a button in front of drifting words. */
class StartPanel extends DriftingPanel {
	private static final long serialVersionUID = 1L;

	private final JButton startButton = new FlatButton("Start Game", 38, 280, 84);

	StartPanel(Runnable startGame) {
		Color color = Theme.getRoundColor(0);
		startButton.setBackground(color);
		startButton.setForeground(Theme.getContrastingColor(color));
		startButton.addActionListener(e -> startGame.run());
		add(startButton);
	}

	JButton getStartButton() {
		return startButton;
	}
}
