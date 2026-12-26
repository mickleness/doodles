package com.pump.rollover;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextLayout;
import java.awt.geom.RoundRectangle2D;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import javax.swing.JComponent;
import javax.swing.Timer;

import com.pump.words.WordList;

/**
 * A pretend dialog that gives a hint. It slides in from
 * the right, and when it's dismissed it slides away to the left.
 * <p>
 * This is meant to be a glass pane, so while the dialog is open it receives every
 * mouse click in the window.
 */
class HintDialog extends JComponent {
	private static final long serialVersionUID = 1L;

	private static final int SLIDE_MILLIS = 380;
	private static final int MAX_WIDTH = 340;
	private static final int HEIGHT = 130;
	private static final int PADDING = 14;
	private static final int SUGGESTION_COUNT = 3;
	/** With fewer possible words than this, hints help to narrow them down. */
	private static final int MIN_RANDOM_WORDS = 8;
	private static final Color TEXT = new Color(0x2B2B2D);
	private static final Color BORDER = new Color(0xA81010);

	private enum State {
		CLOSED, OPENING, OPEN, CLOSING
	}

	private State state = State.CLOSED;
	private String hint = "";
	private long startNanos;
	/** The dialog's position: 1 is off the right edge, 0 is centered, -1 is off the left edge. */
	private double position;
	private double startPosition;
	private final Timer timer = new Timer(12, e -> tick());

	HintDialog() {
		addMouseListener(new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				dismiss();
			}
		});
	}

	/** Slide in from the right. Any words in the hint that are in capitals are bold. */
	void open(String hint) {
		this.hint = hint;
		position = 1;
		setVisible(true);
		slide(State.OPENING);
	}

	/**
	 * Slide away to the left.
	 *
	 * @return false if the dialog wasn't open.
	 */
	boolean dismiss() {
		if (!isOpen())
			return false;
		slide(State.CLOSING);
		return true;
	}

	/** Hide immediately. */
	void close() {
		timer.stop();
		state = State.CLOSED;
		setVisible(false);
	}

	/** Whether the dialog is waiting to be dismissed. */
	boolean isOpen() {
		return state == State.OPENING || state == State.OPEN;
	}

	/** Once the dialog is on its way out, let clicks through to the game. */
	@Override
	public boolean contains(int x, int y) {
		return isOpen() && super.contains(x, y);
	}

	private void slide(State newState) {
		state = newState;
		startPosition = position;
		startNanos = System.nanoTime();
		timer.restart();
		repaint();
	}

	private void tick() {
		double t = Math.min(1, (System.nanoTime() - startNanos) / 1_000_000.0 / SLIDE_MILLIS);
		if (state == State.OPENING) {
			// slow down as it arrives
			position = startPosition * Math.pow(1 - t, 3);
			if (t >= 1) {
				state = State.OPEN;
				timer.stop();
			}
		} else {
			// speed up as it leaves
			position = startPosition + (-1 - startPosition) * t * t;
			if (t >= 1)
				close();
		}
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		if (state == State.CLOSED)
			return;
		Graphics2D g = (Graphics2D) g0.create();
		try {
			Theme.antialias(g);
			int width = Math.min(MAX_WIDTH, getWidth() - 24);
			double x = (getWidth() - width) / 2.0 + position * (getWidth() + width) / 2.0;
			double y = (getHeight() - HEIGHT) * 0.4;
			g.translate(x, y);

			for (int i = 8; i > 0; i--) {
				g.setColor(new Color(0, 0, 0, 16));
				g.fill(new RoundRectangle2D.Double(-i, 4 - i, width + 2 * i, HEIGHT + 2 * i, 20 + 2 * i, 20 + 2 * i));
			}
			RoundRectangle2D card = new RoundRectangle2D.Double(0, 0, width, HEIGHT, 20, 20);
			g.setColor(Color.white);
			g.fill(card);
			g.setColor(BORDER);
			g.setStroke(new BasicStroke(3));
			g.draw(card);

			paintText(g, PADDING, width - 2 * PADDING);
		} finally {
			g.dispose();
		}
	}

	/** Paint the wrapped text, centered in the dialog. */
	private void paintText(Graphics2D g, int x, int width) {
		AttributedString text = createText();
		LineBreakMeasurer measurer = new LineBreakMeasurer(text.getIterator(), g.getFontRenderContext());
		int end = text.getIterator().getEndIndex();
		List<TextLayout> lines = new ArrayList<>();
		float textHeight = 0;
		while (measurer.getPosition() < end) {
			TextLayout line = measurer.nextLayout(width);
			lines.add(line);
			textHeight += line.getAscent() + line.getDescent() + line.getLeading();
		}
		float y = (HEIGHT - textHeight) / 2;
		g.setColor(TEXT);
		for (TextLayout line : lines) {
			y += line.getAscent();
			line.draw(g, x + (width - line.getVisibleAdvance()) / 2, y);
			y += line.getDescent() + line.getLeading();
		}
	}

	private AttributedString createText() {
		return Theme.emphasizeWords(hint, Theme.textFont(20), Theme.displayFont(18).deriveFont(Font.BOLD));
	}

	/** Suggest a few words, but never the answer. */
	static String createHint(RolloverGame game, Random random) {
		List<String> possibleWords = game.getPossibleWords();
		String introduction;
		if (isLastGuess(game))
			// guessing one of these would lose the game
			introduction = "Think about the letters in ";
		else if (isNarrowing(game, possibleWords))
			introduction = "To narrow it down, try ";
		else
			introduction = "If I were you, I might try guessing ";
		return introduction + "%s, %s, or %s".formatted(getSuggestions(game, possibleWords, random).toArray());
	}

	private static boolean isLastGuess(RolloverGame game) {
		return game.getEmptyRowCount() == 1;
	}

	/** Whether to suggest words that help work out the answer, instead of words that could be right. */
	private static boolean isNarrowing(RolloverGame game, List<String> possibleWords) {
		return possibleWords.size() < MIN_RANDOM_WORDS || isLastGuess(game);
	}

	/**
	 * Return three words. When there are a lot of possible words these are random ones.
	 * When there are only a few, these are the words that would rule out the most of
	 * them, and preferably find letters the player is missing.
	 */
	static List<String> getSuggestions(RolloverGame game, List<String> possibleWords, Random random) {
		boolean narrow = isNarrowing(game, possibleWords);
		List<String> words = new ArrayList<>(narrow ? WordList.getAnswers() : possibleWords);
		words.remove(game.getWord());
		words.removeIf(game::isGuessed);
		// if these were suggested, the player could tell the answer is one of the others
		if (narrow)
			words.removeAll(possibleWords);
		Collections.shuffle(words, random);
		if (narrow) {
			Clues clues = new Clues(game.getGuesses(), game.getWord());
			Map<String, Integer> remaining = new HashMap<>();
			Map<String, Integer> discoveries = new HashMap<>();
			for (String word : words) {
				remaining.put(word, countRemaining(word, possibleWords));
				discoveries.put(word, countDiscoveries(word, game.getWord(), clues));
			}
			// words that are equally good stay in random order
			words.sort(Comparator.<String>comparingInt(remaining::get)
					.thenComparing(discoveries::get, Comparator.reverseOrder()));
		}
		return words.subList(0, SUGGESTION_COUNT);
	}

	/**
	 * Return how many letters of the answer a guess would reveal for the first time. If
	 * the player has already found every letter, this is how many it would put in the
	 * right place for the first time.
	 */
	private static int countDiscoveries(String guess, String answer, Clues clues) {
		int newLetters = 0;
		boolean foundAll = true;
		for (int letter : answer.chars().distinct().toArray()) {
			int known = clues.getKnownCount((char) letter);
			int count = countLetter(answer, letter);
			if (known < count)
				foundAll = false;
			newLetters += Math.max(0, Math.min(countLetter(guess, letter), count) - known);
		}
		if (!foundAll)
			return newLetters;
		return (int) IntStream.range(0, guess.length()).filter(column -> guess.charAt(column) == answer.charAt(column)
				&& clues.getPlacement(guess.charAt(column), column) != Clues.Placement.CERTAIN).count();
	}

	private static int countLetter(String word, int letter) {
		return (int) word.chars().filter(c -> c == letter).count();
	}

	/**
	 * Return a number that is lower the more a guess is expected to narrow down the
	 * possible words: how many would still be possible, added up for every word that
	 * could be the answer.
	 */
	static int countRemaining(String guess, List<String> possibleWords) {
		Map<List<Mark>, Integer> counts = new HashMap<>();
		for (String word : possibleWords) {
			// once a word is guessed there's nothing left to work out
			if (!word.equals(guess))
				counts.merge(List.of(RolloverGame.score(guess, word)), 1, Integer::sum);
		}
		return counts.values().stream().mapToInt(count -> count * count).sum();
	}
}
