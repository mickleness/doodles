package com.pump.spareparts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import com.pump.words.WordList;

/**
 * A way for one word to give 1 to 3 letters to another. This turns both of them into new words: the letters
 * cover some of the target's, and there are different letters under the ones that leave the source.
 *
 * @param source the index of the word that gives letters away.
 * @param target the index of the word that gets them.
 * @param from the columns that the letters leave.
 * @param to the column that each of those letters goes to.
 */
record WordTrade(int source, int target, List<Integer> from, List<Integer> to, String newSource, String newTarget) {
	/** How many letters can move at once, starting with the best. The others are only used if there's no other way. */
	private static final List<Integer> SIZES = List.of(2, 1, 3);
	private static final int MAX_SIZE = Collections.max(SIZES);

	/** A trade, before picking which word the source turns into. */
	private record Option(int source, int target, List<Integer> from, List<Integer> to, List<String> newSources,
			String newTarget) {
	}

	/**
	 * Return a random trade, or null if there isn't one.
	 *
	 * @param used the words that can't be made.
	 */
	static WordTrade find(List<String> words, Set<String> used, Random random) {
		// for each word, what it can turn into, grouped by which columns change
		List<Map<List<Integer>, List<String>>> changes = new ArrayList<>();
		for (String word : words) {
			Map<List<Integer>, List<String>> map = new HashMap<>();
			for (String answer : WordList.getAnswers()) {
				List<Integer> columns = getChanges(word, answer);
				if (columns.size() <= MAX_SIZE && !used.contains(answer))
					map.computeIfAbsent(columns, c -> new ArrayList<>()).add(answer);
			}
			changes.add(map);
		}

		// grouped by how many letters move
		Map<Integer, List<Option>> options = new HashMap<>();
		for (int target = 0; target < words.size(); target++) {
			for (Map.Entry<List<Integer>, List<String>> change : changes.get(target).entrySet()) {
				List<Integer> to = change.getKey();
				for (String newTarget : change.getValue()) {
					for (int source = 0; source < words.size(); source++) {
						if (source == target)
							continue;
						for (List<Integer> from : findColumns(words.get(source), newTarget, to)) {
							List<String> newSources = changes.get(source)
									.getOrDefault(from.stream().sorted().toList(), List.of()).stream()
									.filter(word -> !word.equals(newTarget)).toList();
							if (!newSources.isEmpty())
								options.computeIfAbsent(to.size(), size -> new ArrayList<>())
										.add(new Option(source, target, from, to, newSources, newTarget));
						}
					}
				}
			}
		}
		if (options.isEmpty())
			return null;
		int size = SIZES.stream().filter(options::containsKey).findFirst().orElseThrow();
		Option option = pick(options.get(size), random);
		return new WordTrade(option.source, option.target, option.from, option.to, pick(option.newSources, random),
				option.newTarget);
	}

	private static <T> T pick(List<T> list, Random random) {
		return list.get(random.nextInt(list.size()));
	}

	/** Return the columns where two words are different. */
	private static List<Integer> getChanges(String a, String b) {
		return IntStream.range(0, a.length()).filter(i -> a.charAt(i) != b.charAt(i)).boxed().toList();
	}

	/** Return every way to spell some of a new word's letters with different columns of another word. */
	private static List<List<Integer>> findColumns(String word, String newWord, List<Integer> newColumns) {
		List<List<Integer>> results = List.of(List.of());
		for (int newColumn : newColumns) {
			List<List<Integer>> longer = new ArrayList<>();
			for (List<Integer> columns : results) {
				for (int i = 0; i < word.length(); i++) {
					if (word.charAt(i) == newWord.charAt(newColumn) && !columns.contains(i)) {
						List<Integer> next = new ArrayList<>(columns);
						next.add(i);
						longer.add(next);
					}
				}
			}
			results = longer;
		}
		return results;
	}
}
