package com.pump.words;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * This shows every word in "enable1_5_letter_words.txt" one at a time. Press "j" to mark
 * the current word as an answer, or press "f" to mark it as not an answer. Either key then moves to
 * the next word. Answers are stored in "enable1_answers_5_letter_words.txt".
 * <p>
 * Press the left/right arrow keys to move through the list without changing anything. You can
 * use "j" and "f" to reassign any word you go back to.
 * <p>
 * The current position is stored in a preference, so you can close this app and resume later.
 * <p>
 * This edits the files in the source tree (not the classpath), so it should be run from the
 * project's root directory. Alternatively the first argument can be the directory containing
 * both files.
 */
public class AnswerWordPicker extends JPanel {
    private static final String ALL_WORDS_FILENAME = "enable1_5_letter_words.txt";
    private static final String ANSWERS_FILENAME = "enable1_answers_5_letter_words.txt";

    /** The index (ignoring comments) of the current word. This equals the word count when finished. */
    private static final String PREF_WORD_INDEX = "wordIndex";

    public static void main(String[] args) {
        Path dir = Path.of(args.length > 0 ? args[0] : "src/main/resources/com/pump/words");
        SwingUtilities.invokeLater(() -> {
            try {
                JFrame frame = new JFrame("Answer Word Picker");
                frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                frame.add(new AnswerWordPicker(dir));
                frame.pack();
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);
            } catch (IOException e) {
                JOptionPane.showMessageDialog(null, "Could not read the word lists in:\n"
                        + dir.toAbsolutePath() + "\n\n" + e, "Error", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
        });
    }

    private final Preferences prefs = Preferences.userNodeForPackage(AnswerWordPicker.class)
            .node("AnswerWordPicker");
    private final Path answersFile;
    private final List<String> words;
    private final Set<String> answers = new HashSet<>();
    private int wordIndex;

    /** True while "j" or "f" is held down, so auto-repeating keys don't race through words. */
    private boolean keyHeld = false;

    private final JLabel wordLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel statusLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel progressLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel answerCountLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JProgressBar progressBar;

    public AnswerWordPicker(Path dir) throws IOException {
        super(new BorderLayout(0, 20));
        answersFile = dir.resolve(ANSWERS_FILENAME);
        words = Files.readAllLines(dir.resolve(ALL_WORDS_FILENAME), StandardCharsets.UTF_8).stream()
                .map(String::trim)
                .filter(AnswerWordPicker::isWord)
                .toList();
        for (String line : Files.readAllLines(answersFile, StandardCharsets.UTF_8)) {
            if (isWord(line.trim()))
                answers.add(line.trim());
        }
        wordIndex = Math.clamp(prefs.getInt(PREF_WORD_INDEX, 0), 0, words.size());
        progressBar = new JProgressBar(0, words.size());

        wordLabel.setFont(wordLabel.getFont().deriveFont(40f));

        JPanel wordPanel = new JPanel(new BorderLayout());
        wordPanel.add(wordLabel, BorderLayout.CENTER);
        wordPanel.add(statusLabel, BorderLayout.SOUTH);

        JPanel progressPanel = new JPanel(new BorderLayout(0, 6));
        progressPanel.add(progressBar, BorderLayout.CENTER);

        JPanel countsPanel = new JPanel(new GridLayout(0, 1, 0, 6));
        countsPanel.add(progressLabel);
        countsPanel.add(answerCountLabel);
        progressPanel.add(countsPanel, BorderLayout.SOUTH);

        add(new JLabel("f = not an answer, j = answer, \u2190/\u2192 = browse", SwingConstants.CENTER), BorderLayout.NORTH);
        add(wordPanel, BorderLayout.CENTER);
        add(progressPanel, BorderLayout.SOUTH);
        setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        setPreferredSize(new Dimension(400, 250));

        bindReviewKey(KeyEvent.VK_J, true);
        bindReviewKey(KeyEvent.VK_F, false);
        bindArrowKey(KeyEvent.VK_LEFT, -1);
        bindArrowKey(KeyEvent.VK_RIGHT, 1);
        refresh();
    }

    private static boolean isWord(String line) {
        return !line.isEmpty() && !line.startsWith("#");
    }

    /** Unlike the review keys, holding down an arrow key keeps moving. */
    private void bindArrowKey(int keyCode, int delta) {
        String name = "move-" + keyCode;
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                moveTo(wordIndex + delta);
            }
        });
    }

    private void bindReviewKey(int keyCode, boolean isAnswer) {
        InputMap inputMap = getInputMap(WHEN_IN_FOCUSED_WINDOW);
        String pressed = "pressed-" + keyCode;
        String released = "released-" + keyCode;
        inputMap.put(KeyStroke.getKeyStroke(keyCode, 0, false), pressed);
        inputMap.put(KeyStroke.getKeyStroke(keyCode, 0, true), released);
        getActionMap().put(pressed, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!keyHeld) {
                    keyHeld = true;
                    reviewWord(isAnswer);
                }
            }
        });
        getActionMap().put(released, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                keyHeld = false;
            }
        });
    }

    private void reviewWord(boolean isAnswer) {
        if (wordIndex >= words.size())
            return;

        try {
            setAnswer(words.get(wordIndex), isAnswer);
            moveTo(wordIndex + 1);
            // flush now, so our position survives even if the IDE kills this process
            prefs.flush();
        } catch (IOException | BackingStoreException e) {
            // the dialog may swallow the key release
            keyHeld = false;
            JOptionPane.showMessageDialog(this, "Could not save:\n" + e, "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void moveTo(int newIndex) {
        wordIndex = Math.clamp(newIndex, 0, words.size());
        prefs.putInt(PREF_WORD_INDEX, wordIndex);
        refresh();
    }

    /** Add or remove a word in the answers file, keeping comments and alphabetical order. */
    private void setAnswer(String word, boolean isAnswer) throws IOException {
        if (isAnswer == answers.contains(word))
            return;

        List<String> lines = new ArrayList<>(Files.readAllLines(answersFile, StandardCharsets.UTF_8));
        lines.removeIf(line -> line.trim().equals(word));
        if (isAnswer) {
            int insertAt = 0;
            while (insertAt < lines.size()
                    && (!isWord(lines.get(insertAt).trim()) || lines.get(insertAt).trim().compareTo(word) < 0))
                insertAt++;
            lines.add(insertAt, word);
        }

        // write to a temp file first, so an interrupted save can't truncate the real file
        Path tempFile = answersFile.resolveSibling(ANSWERS_FILENAME + ".tmp");
        Files.writeString(tempFile, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        Files.move(tempFile, answersFile, StandardCopyOption.REPLACE_EXISTING);

        if (isAnswer)
            answers.add(word);
        else
            answers.remove(word);
    }

    private void refresh() {
        boolean done = wordIndex >= words.size();
        wordLabel.setText(done ? "All done!" : words.get(wordIndex));
        boolean isAnswer = !done && answers.contains(words.get(wordIndex));
        statusLabel.setText(done ? " " : isAnswer ? "Answer" : "Not an answer");
        statusLabel.setForeground(isAnswer ? new Color(0, 128, 0) : Color.GRAY);
        progressBar.setValue(wordIndex);
        progressLabel.setText(String.format("Word %,d of %,d",
                Math.min(wordIndex + 1, words.size()), words.size()));
        answerCountLabel.setText(String.format("Answers: %,d", answers.size()));
    }
}
