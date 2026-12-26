package com.pump.rollover;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Random;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

/**
 * A Wordle variation that goes on until the board fills up. See
 * {@link RolloverGame} for the rules.
 */
public class RolloverApp extends JFrame {
	private static final long serialVersionUID = 1L;

	private static final String VERSION = "0.5";

	/** The dialog wraps each paragraph. A backslash continues a paragraph on the next line of code. */
	private static final String RULES = """
			Solve %d random words on one board that holds %d guesses.

			Type a 5-letter word and press enter.
			  •  Tiles that exactly match the secret word are filled with a solid color.
			  •  Tiles that are in the secret word but are not in that spot have an outline.
			  •  Tiles that are gray are not in the secret word.

			As you type a letter is filled with a solid color if your guesses prove it's in the \
			right place, or a letter gets a dashed outline if your previous guesses prove it can't be. \
			The outline around the row is dashed if it can't be the answer.

			When you solve the current word: the first guess and your most recent guess roll away, \
			and any remaining guesses are recolored based on the next secret word.

			If you're stuck, click \"Show Hint\" for a few words to try.

			Most of your guesses from one word may carry over to the next word, so it helps to always \
			focus on unused letters. You cannot reuse the same word.
			""".formatted(RolloverGame.WORD_COUNT, RolloverGame.MAX_ROWS);

	/** Wide enough for each bullet to fit on one line. */
	private static final int RULES_WIDTH = 555;
	private static final int RULES_LOGO_WIDTH = 395;

	public static void main(String[] args) {
		// on Mac: these have to be set before any UI is created
		System.setProperty("apple.laf.useScreenMenuBar", "true");
		System.setProperty("apple.awt.application.name", "Rollover");
		SwingUtilities.invokeLater(() -> {
			try {
				UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			} catch (Exception e) {
				// the default look and feel is fine
			}
			new RolloverApp().setVisible(true);
		});
	}

	/** How long the player has to see how the game ended before the next screen. */
	private static final int GAME_OVER_DELAY = 2200;

	private final CardLayout cards = new CardLayout();
	private final JPanel screens = new JPanel(cards);
	private final RolloverPanel panel = new RolloverPanel(this::gameOver);
	private final StartPanel startPanel = new StartPanel(this::startNewGame);
	private final GameOverPanel gameOverPanel = new GameOverPanel(this::startNewGame);
	private final Timer gameOverTimer = new Timer(GAME_OVER_DELAY, e -> showGameOver());

	public RolloverApp() {
		super("Rollover " + VERSION);
		gameOverTimer.setRepeats(false);
		screens.add(startPanel, "start");
		screens.add(panel, "game");
		screens.add(gameOverPanel, "game over");
		setContentPane(screens);
		Logo.showAppIcon(this, Logo.class);
		setJMenuBar(createMenuBar());
		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		setUndecorated(true);
		makeDraggable();
		pack();
		Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
		setSize(Math.min(getWidth(), screen.width), Math.min(getHeight(), screen.height));
		setMinimumSize(new Dimension(420, 560));
		setLocationRelativeTo(null);
		showScreen(startPanel, "start", startPanel.getStartButton());
	}

	/**
	 * There's no title bar, so let the player move the window by dragging anything
	 * that doesn't respond to clicks: the header, the board or the background.
	 */
	private void makeDraggable() {
		MouseAdapter dragger = new MouseAdapter() {
			/** Where the mouse is relative to the window, or null if this isn't a drag. */
			private Point offset;

			@Override
			public void mousePressed(MouseEvent e) {
				offset = null;
				if (SwingUtilities.isLeftMouseButton(e)) {
					Point mouse = e.getLocationOnScreen();
					offset = new Point(mouse.x - getX(), mouse.y - getY());
				}
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				if (offset != null) {
					Point mouse = e.getLocationOnScreen();
					setLocation(mouse.x - offset.x, mouse.y - offset.y);
				}
			}
		};
		for (JPanel screen : List.of(startPanel, panel, gameOverPanel)) {
			screen.addMouseListener(dragger);
			screen.addMouseMotionListener(dragger);
		}
	}

	private JMenuBar createMenuBar() {
		int menuMask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
		JMenu menu = new JMenu("Game");

		JMenuItem newGame = new JMenuItem("New Game");
		newGame.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_N, menuMask));
		newGame.addActionListener(e -> startNewGame());
		menu.add(newGame);

		JMenuItem hint = new JMenuItem(panel.getHintAction());
		hint.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_I, menuMask));
		menu.add(hint);

		menu.addSeparator();
		JMenuItem rules = new JMenuItem("How to Play");
		rules.addActionListener(e -> JOptionPane.showMessageDialog(this, createRulesMessage(), "How to Play",
				JOptionPane.PLAIN_MESSAGE));
		menu.add(rules);

		GameSite.ROLLOVER.addOtherGames(menu);
		new AboutDialog(this, GameSite.ROLLOVER, VERSION, Logo.createIcon(AboutDialog.LOGO_WIDTH)).install(menu);

		if (!System.getProperty("os.name").startsWith("Mac")) {
			// there's no close button, and only Macs have Quit in the application menu
			menu.addSeparator();
			JMenuItem quit = new JMenuItem("Quit");
			quit.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_Q, menuMask));
			quit.addActionListener(e -> System.exit(0));
			menu.add(quit);
		}

		JMenuBar bar = new JMenuBar();
		bar.add(menu);
		return bar;
	}

	/** Create the logo with the rules below it. */
	private static JPanel createRulesMessage() {
		JPanel message = new JPanel(new BorderLayout(0, 14));
		message.setOpaque(false);
		message.add(new JLabel(Logo.createWordmark(RULES_LOGO_WIDTH)), BorderLayout.NORTH);
		message.add(createRulesText(), BorderLayout.CENTER);
		return message;
	}

	static JTextArea createRulesText() {
		JTextArea text = new JTextArea(RULES.strip());
		text.setFont(Theme.textFont(16));
		text.setEditable(false);
		text.setFocusable(false);
		text.setOpaque(false);
		text.setLineWrap(true);
		text.setWrapStyleWord(true);
		// the height depends on the width, so that has to be set first
		text.setSize(RULES_WIDTH, Short.MAX_VALUE);
		text.setPreferredSize(text.getPreferredSize());
		return text;
	}

	/** Go to the next screen after a moment. */
	private void gameOver(RolloverGame game) {
		gameOverPanel.setGame(game);
		gameOverTimer.restart();
	}

	private void showGameOver() {
		showScreen(gameOverPanel, "game over", gameOverPanel.getPlayButton());
	}

	/** Show a screen that isn't the game. The Return key clicks its button. */
	private void showScreen(DriftingPanel screen, String name, JButton button) {
		screen.start();
		cards.show(screens, name);
		getRootPane().setDefaultButton(button);
		button.requestFocusInWindow();
	}

	private void startNewGame() {
		gameOverTimer.stop();
		startPanel.stop();
		gameOverPanel.stop();
		getRootPane().setDefaultButton(null);
		cards.show(screens, "game");
		panel.setGame(new RolloverGame(new Random()));
	}
}
