package com.pump.spareparts;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import com.pump.words.Pronunciations;
import com.pump.words.WordList;

/**
 * A tool for writing a set of puzzles, like "puzzles.txt". This either looks for the largest
 * set it can, or checks a file.
 * <p>
 * In a set, a source word isn't used for anything else. Any other word is used at most
 * twice, but never to make the same change again. Different sets have nothing to do with
 * each other, so use a different seed for each one.
 * <p>
 * New letters that are side by side are easier to spot, so the last argument of --build is how
 * many words in each puzzle can have those: 0, 1 or 2. Fewer means a smaller set.
 * <p>
 * Usage: PuzzleFinder --build seconds seed maxAdjacent, or PuzzleFinder --check file
 */
public class PuzzleFinder {
	private static final int LENGTH = SparePartsPuzzle.WORD_LENGTH;
	private static final int MAX_USES = 2;
	/** The fewest puzzles to have between two puzzles that use the same word. */
	private static final int MIN_GAP = 40;
	/** Every way to split five letters into one letter and two pairs. */
	private static final int[][] SPLITS = createSplits();

	public static void main(String[] args) throws IOException {
		if (args.length == 2 && args[0].equals("--check")) {
			check(Path.of(args[1]));
		} else if (args.length == 4 && args[0].equals("--build")) {
			PuzzleFinder finder = new PuzzleFinder(new Random(Long.parseLong(args[2])),
					Integer.parseInt(args[3]));
			finder.build(Double.parseDouble(args[1])).forEach(System.out::println);
		} else {
			System.err.println("usage: PuzzleFinder --build seconds seed maxAdjacent, or PuzzleFinder --check file");
			System.exit(1);
		}
	}

	/** One familiar word that turns into another, and whether the vowel pattern changes. */
	private record Change(int word, int answer, String text, boolean soundsDifferent,
			boolean adjacent) {
		/** The same for a change and its reverse. */
		long key() {
			return Math.min(word, answer) * 100_000L + Math.max(word, answer);
		}
	}

	private record Candidate(int source, Change[] changes) {
	}

	private final Random random;
	/** The most words in a puzzle that can have two new letters side by side. */
	private final int maxAdjacent;
	/** The familiar words, in lower case. */
	private final List<String> words = WordList.getAnswers().stream().map(String::toLowerCase).toList();
	/** How many real words putting a letter, or two letters, on each word can make. */
	private final int[][] oneLetterCounts = new int[words.size()][26];
	private final int[][] twoLetterCounts = new int[words.size()][26 * 26];
	/** The changes that a letter, or two letters, can make. */
	private final List<List<Change>> oneLetterChanges = new ArrayList<>();
	private final List<List<Change>> twoLetterChanges = new ArrayList<>();

	/** The current set. Each of these maps to the puzzles that use something. */
	private final Set<Candidate> selected = new LinkedHashSet<>();
	private final List<List<Candidate>> usersOfWord = new ArrayList<>();
	private final Map<Long, Candidate> userOfChange = new HashMap<>();
	private final Candidate[] userOfSource = new Candidate[words.size()];

	private PuzzleFinder(Random random, int maxAdjacent) {
		this.random = random;
		this.maxAdjacent = maxAdjacent;
		Map<String, Integer> indices = new HashMap<>();
		for (int i = 0; i < words.size(); i++) {
			indices.put(words.get(i), i);
			usersOfWord.add(new ArrayList<>());
		}
		for (int i = 0; i < 26; i++)
			oneLetterChanges.add(new ArrayList<>());
		for (int i = 0; i < 26 * 26; i++)
			twoLetterChanges.add(new ArrayList<>());
		// compare every pair of words, instead of trying every letter
		List<String> accepted = WordList.getAcceptedWords().stream().map(String::toLowerCase).sorted().toList();
		for (int i = 0; i < words.size(); i++) {
			String word = words.get(i);
			for (String result : accepted)
				addChange(i, word, result, indices);
		}
	}

	private void addChange(int index, String word, String result, Map<String, Integer> indices) {
		int count = 0;
		int first = 0;
		int second = 0;
		for (int c = 0; c < LENGTH; c++) {
			if (word.charAt(c) != result.charAt(c)) {
				if (++count > 2)
					return;
				first = second;
				second = result.charAt(c) - 'a';
			}
		}
		if (count == 0)
			return;
		int key = count == 1 ? second : getPair(first, second);
		(count == 1 ? oneLetterCounts : twoLetterCounts)[index][key]++;
		if (indices.containsKey(result)) {
			StringBuilder text = new StringBuilder(result);
			for (int c = 0; c < LENGTH; c++) {
				if (word.charAt(c) != result.charAt(c))
					text.setCharAt(c, Character.toUpperCase(result.charAt(c)));
			}
			(count == 1 ? oneLetterChanges : twoLetterChanges).get(key).add(new Change(index, indices.get(result),
					text.toString(), Pronunciations.isVowelPatternDifferent(word, result),
					hasAdjacentLetters(text.toString())));
		}
	}

	/** Whether an answer has two new letters side by side. */
	private static boolean hasAdjacentLetters(String answer) {
		return IntStream.range(1, LENGTH)
				.anyMatch(i -> Character.isUpperCase(answer.charAt(i - 1)) && Character.isUpperCase(answer.charAt(i)));
	}

	private static int getPair(int letter1, int letter2) {
		return Math.min(letter1, letter2) * 26 + Math.max(letter1, letter2);
	}

	/** Each split lists the positions of the single letter, the first pair and the second pair. */
	private static int[][] createSplits() {
		List<int[]> splits = new ArrayList<>();
		for (int single = 0; single < LENGTH; single++) {
			int[] rest = new int[4];
			for (int i = 0, n = 0; i < LENGTH; i++) {
				if (i != single)
					rest[n++] = i;
			}
			for (int[] order : new int[][] { { 0, 1, 2, 3 }, { 0, 2, 1, 3 }, { 0, 3, 1, 2 } }) {
				splits.add(new int[] { single, rest[order[0]], rest[order[1]], rest[order[2]], rest[order[3]] });
				splits.add(new int[] { single, rest[order[2]], rest[order[3]], rest[order[0]], rest[order[1]] });
			}
		}
		return splits.toArray(int[][]::new);
	}

	/** Whether a puzzle has one solution, no matter which word is taken apart and which gets one letter. */
	private boolean hasOneSolution(int source, Change[] changes) {
		int[] all = { source, changes[0].word, changes[1].word, changes[2].word };
		for (int i = 0; i < all.length; i++) {
			int expected = i == 0 ? 1 : 0;
			int[] others = { all[(i + 1) % 4], all[(i + 2) % 4], all[(i + 3) % 4] };
			if (countSolutions(words.get(all[i]), others, expected + 1) != expected)
				return false;
		}
		return true;
	}

	/** Return how many solutions there are, but stop counting at a limit. */
	private int countSolutions(String source, int[] others, int limit) {
		int total = 0;
		// a source word that repeats a letter can be split the same way twice
		Set<Integer> seen = new HashSet<>();
		boolean repeats = source.chars().distinct().count() < LENGTH;
		for (int[] split : SPLITS) {
			int single = source.charAt(split[0]) - 'a';
			int pair1 = getPair(source.charAt(split[1]) - 'a', source.charAt(split[2]) - 'a');
			int pair2 = getPair(source.charAt(split[3]) - 'a', source.charAt(split[4]) - 'a');
			if (repeats && !seen.add((single * 676 + pair1) * 676 + pair2))
				continue;
			// both orders of the pairs are in the list, so only rotate the words
			for (int i = 0; i < 3; i++) {
				int count = oneLetterCounts[others[i]][single];
				if (count > 0)
					total += count * twoLetterCounts[others[(i + 1) % 3]][pair1]
							* twoLetterCounts[others[(i + 2) % 3]][pair2];
			}
			if (total >= limit)
				return limit;
		}
		return total;
	}

	/** Return a random puzzle, preferring words that aren't used much, or null if this attempt failed. */
	private Candidate createCandidate(int source) {
		String text = words.get(source);
		int[] split = SPLITS[random.nextInt(SPLITS.length)];
		List<List<Change>> options = List.of(oneLetterChanges.get(text.charAt(split[0]) - 'a'),
				twoLetterChanges.get(getPair(text.charAt(split[1]) - 'a', text.charAt(split[2]) - 'a')),
				twoLetterChanges.get(getPair(text.charAt(split[3]) - 'a', text.charAt(split[4]) - 'a')));
		Change[] changes = new Change[3];
		boolean soundsDifferent = false;
		int adjacentCount = 0;
		for (int i = 0; i < 3; i++) {
			List<Change> list = options.get(i);
			if (list.isEmpty())
				return null;
			int bestCost = Integer.MAX_VALUE;
			for (int attempt = random.nextInt(1, 7); attempt > 0; attempt--) {
				Change change = list.get(random.nextInt(list.size()));
				if (change.adjacent && adjacentCount == maxAdjacent)
					continue;
				int cost = getCost(change.word) + getCost(change.answer) + (userOfChange.containsKey(change.key()) ? 3 : 0);
				if (cost < bestCost) {
					changes[i] = change;
					bestCost = cost;
				}
			}
			if (changes[i] == null)
				return null;
			if (changes[i].adjacent)
				adjacentCount++;
			if (SparePartsPuzzle.isFinalYMoved(text, changes[i].text))
				return null;
			soundsDifferent |= changes[i].soundsDifferent;
		}
		if (!soundsDifferent)
			return null;
		int[] all = getWords(source, changes);
		for (int i = 0; i < all.length; i++) {
			for (int j = 0; j < i; j++) {
				if (all[i] == all[j])
					return null;
			}
		}
		return hasOneSolution(source, changes) ? new Candidate(source, changes) : null;
	}

	/** Return how hard it would be to use a word again. */
	private int getCost(int word) {
		return userOfSource[word] != null || usersOfWord.get(word).size() == MAX_USES ? 3 : 0;
	}

	private static int[] getWords(int source, Change[] changes) {
		return new int[] { source, changes[0].word, changes[0].answer, changes[1].word, changes[1].answer,
				changes[2].word, changes[2].answer };
	}

	/** Return the puzzles that have to be removed to make room for another one. */
	private Set<Candidate> getConflicts(Candidate candidate) {
		Set<Candidate> conflicts = new LinkedHashSet<>(usersOfWord.get(candidate.source));
		if (userOfSource[candidate.source] != null)
			conflicts.add(userOfSource[candidate.source]);
		int[] all = getWords(candidate.source, candidate.changes);
		for (Change change : candidate.changes) {
			Candidate user = userOfChange.get(change.key());
			if (user != null)
				conflicts.add(user);
		}
		for (int i = 1; i < all.length; i++) {
			if (userOfSource[all[i]] != null)
				conflicts.add(userOfSource[all[i]]);
			List<Candidate> users = usersOfWord.get(all[i]);
			if (users.size() == MAX_USES && users.stream().noneMatch(conflicts::contains))
				conflicts.add(users.get(random.nextInt(MAX_USES)));
		}
		return conflicts;
	}

	private void add(Candidate candidate) {
		selected.add(candidate);
		userOfSource[candidate.source] = candidate;
		for (Change change : candidate.changes) {
			usersOfWord.get(change.word).add(candidate);
			usersOfWord.get(change.answer).add(candidate);
			userOfChange.put(change.key(), candidate);
		}
	}

	private void remove(Candidate candidate) {
		selected.remove(candidate);
		userOfSource[candidate.source] = null;
		for (Change change : candidate.changes) {
			usersOfWord.get(change.word).remove(candidate);
			usersOfWord.get(change.answer).remove(candidate);
			userOfChange.remove(change.key());
		}
	}

	/**
	 * Keep adding random puzzles. When there isn't room, a new puzzle can replace an old
	 * one. At first it can sometimes replace two, which helps to find a better set later.
	 */
	private List<SparePartsPuzzle> build(double seconds) {
		long start = System.nanoTime();
		List<Candidate> best = List.of();
		// words that can't change into many others are best used as sources
		int[] changeCounts = new int[words.size()];
		for (List<List<Change>> lists : List.of(oneLetterChanges, twoLetterChanges))
			lists.forEach(list -> list.forEach(change -> changeCounts[change.word]++));
		List<Integer> sources = new ArrayList<>();
		for (int i = 0; i < words.size(); i++) {
			sources.add(i);
			for (int n = 0; n < 4 && changeCounts[i] < 8; n++)
				sources.add(i);
		}
		while (true) {
			double progress = (System.nanoTime() - start) / 1e9 / seconds;
			if (progress >= 1)
				break;
			double temperature = 0.35 * (1 - progress) + 0.06;
			double chance = Math.exp(-1 / temperature);
			for (int i = 0; i < 2000; i++) {
				Candidate candidate = createCandidate(sources.get(random.nextInt(sources.size())));
				if (candidate == null)
					continue;
				Set<Candidate> conflicts = getConflicts(candidate);
				if (conflicts.size() <= 1 || random.nextDouble() < Math.pow(chance, conflicts.size() - 1)) {
					conflicts.forEach(this::remove);
					add(candidate);
					if (selected.size() > best.size())
						best = List.copyOf(selected);
				}
			}
		}
		System.err.println("found " + best.size());
		return spreadOut(best.stream().map(this::toPuzzle).toList(), random);
	}

	private SparePartsPuzzle toPuzzle(Candidate candidate) {
		List<Change> changes = List.of(candidate.changes);
		return new SparePartsPuzzle(words.get(candidate.source), changes.stream().map(c -> words.get(c.word)).toList(),
				changes.stream().map(Change::text).toList());
	}

	/** Put puzzles in a random order, but keep the ones that share a word apart if possible. */
	static List<SparePartsPuzzle> spreadOut(List<SparePartsPuzzle> puzzles, Random random) {
		List<SparePartsPuzzle> waiting = new ArrayList<>(puzzles);
		Collections.shuffle(waiting, random);
		List<SparePartsPuzzle> results = new ArrayList<>();
		// inserting a puzzle never brings others closer together, so more of them fit as the list grows
		for (int gap = MIN_GAP; !waiting.isEmpty(); gap--) {
			int oldSize;
			do {
				oldSize = waiting.size();
				for (SparePartsPuzzle puzzle : List.copyOf(waiting)) {
					List<Integer> positions = getPositions(results, puzzle, gap);
					if (!positions.isEmpty()) {
						results.add(positions.get(random.nextInt(positions.size())), puzzle);
						waiting.remove(puzzle);
					}
				}
			} while (waiting.size() < oldSize);
		}
		return results;
	}

	/** Return where a puzzle can be inserted so it's far enough from every puzzle that shares a word. */
	private static List<Integer> getPositions(List<SparePartsPuzzle> list, SparePartsPuzzle puzzle, int gap) {
		Set<String> used = new HashSet<>(getWords(puzzle));
		boolean[] tooClose = new boolean[list.size() + 1];
		for (int i = 0; i < list.size(); i++) {
			if (!Collections.disjoint(used, getWords(list.get(i))))
				Arrays.fill(tooClose, Math.max(0, i - gap + 2), Math.min(tooClose.length, i + gap), true);
		}
		return IntStream.range(0, tooClose.length).filter(i -> !tooClose[i]).boxed().toList();
	}

	private static List<String> getWords(SparePartsPuzzle puzzle) {
		return List.of((puzzle.source() + " " + String.join(" ", puzzle.words()) + " "
				+ String.join(" ", puzzle.answers()).toLowerCase()).split(" "));
	}

	/** Check every puzzle in a file, and how often each word is used. */
	private static void check(Path file) throws IOException {
		int problems = 0;
		Set<String> sources = new HashSet<>();
		Map<String, Integer> uses = new HashMap<>();
		Set<Set<String>> changes = new HashSet<>();
		List<SparePartsPuzzle> puzzles = Files.readAllLines(file).stream().map(SparePartsPuzzle::parse).toList();
		for (SparePartsPuzzle puzzle : puzzles) {
			String problem = puzzle.getProblem();
			if (!sources.add(puzzle.source()))
				problem = "repeats " + puzzle.source();
			for (int i = 0; i < puzzle.words().size(); i++) {
				String word = puzzle.words().get(i);
				String answer = puzzle.answers().get(i).toLowerCase();
				uses.merge(word, 1, Integer::sum);
				uses.merge(answer, 1, Integer::sum);
				if (!changes.add(Set.of(word, answer)))
					problem = "repeats " + word + " and " + answer;
			}
			if (problem != null) {
				System.out.println(puzzle + ": " + problem);
				problems++;
			}
		}
		for (Map.Entry<String, Integer> entry : uses.entrySet().stream()
				.sorted(Comparator.comparing(Map.Entry::getKey)).toList()) {
			if (entry.getValue() > MAX_USES || sources.contains(entry.getKey())) {
				System.out.println(entry.getKey() + " is used too often");
				problems++;
			}
		}
		int[] adjacentCounts = new int[4];
		for (SparePartsPuzzle puzzle : puzzles)
			adjacentCounts[(int) puzzle.answers().stream().filter(PuzzleFinder::hasAdjacentLetters).count()]++;
		System.out.printf("Puzzles with 0, 1 and 2 words that have new letters side by side: %d, %d, %d%n",
				adjacentCounts[0], adjacentCounts[1], adjacentCounts[2]);
		System.out.println(puzzles.size() + " puzzles, " + problems + " with problems");
		if (problems > 0)
			System.exit(1);
	}
}
