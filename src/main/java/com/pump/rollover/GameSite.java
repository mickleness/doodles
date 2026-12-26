package com.pump.rollover;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import javax.swing.JMenu;
import javax.swing.JMenuItem;

/**
 * Every game, and the web page that always has its latest release. Each game links to the
 * others. The build scripts keep the pages current, and old copies of the games use these
 * addresses, so don't change them.
 */
public enum GameSite {
	ROLLOVER("Rollover", "rollover"), SPARE_PARTS("Spare Parts", "spare-parts");

	private static final String HOST = "https://mickleness.github.io/doodles/";

	private final String title;
	private final URI address;

	GameSite(String title, String folder) {
		this.title = title;
		address = URI.create(HOST + folder + "/");
	}

	public String getTitle() {
		return title;
	}

	public URI getAddress() {
		return address;
	}

	private List<GameSite> getOthers() {
		return Arrays.stream(values()).filter(site -> site != this).toList();
	}

	/** Add a menu item for each of the other games. */
	public void addOtherGames(JMenu menu) {
		for (GameSite site : getOthers()) {
			JMenuItem item = new JMenuItem("Try " + site.title);
			item.addActionListener(e -> open(site.address));
			menu.add(item);
		}
	}

	/** Return a paragraph of HTML with a link to each of the other games. */
	String getOtherGamesHtml() {
		return "<p>Also try " + getOthers().stream()
				.map(site -> "<a href=\"" + site.address + "\">" + site.title + "</a>")
				.collect(Collectors.joining(", ")) + ".</p>";
	}

	/** Open a page in the user's browser, or start a new message in their email app. */
	static void open(URI link) {
		try {
			if ("mailto".equals(link.getScheme()))
				Desktop.getDesktop().mail(link);
			else
				Desktop.getDesktop().browse(link);
		} catch (IOException | UnsupportedOperationException e) {
			// there's no app for this link
			Toolkit.getDefaultToolkit().beep();
		}
	}
}
