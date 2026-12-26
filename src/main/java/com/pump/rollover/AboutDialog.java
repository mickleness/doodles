package com.pump.rollover;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Frame;
import java.awt.Toolkit;
import java.io.IOException;
import java.net.URI;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.event.HyperlinkEvent;

/** Shows a game's logo, its version and the credits. */
public class AboutDialog {
	public static final int LOGO_WIDTH = 220;
	private static final int FONT_SIZE = 18;
	private static final String TEXT = """
			<html><body style="text-align: center">
			<p>Version %s</p>
			<p>Vibe coded by Claude.<br>Designed by <a href="mailto:jeremy.wood@mac.com">Jeremy Wood</a>.</p>
			%s
			</body></html>
			""";

	private final Frame owner;
	private final String appName;
	private final String version;
	private final Icon logo;
	private final String attribution;
	/** The dialog, or null if it isn't open. */
	private JDialog dialog;

	public AboutDialog(Frame owner, String appName, String version, Icon logo) {
		this(owner, appName, version, logo, "");
	}

	/** @param attribution HTML that credits other people's work, or an empty string. */
	public AboutDialog(Frame owner, String appName, String version, Icon logo, String attribution) {
		this.owner = owner;
		this.appName = appName;
		this.version = version;
		this.logo = logo;
		this.attribution = attribution;
	}

	/** Let the player open this from the Mac's application menu, or from the game's menu on other computers. */
	public void install(JMenu menu) {
		if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_ABOUT)) {
			Desktop.getDesktop().setAboutHandler(e -> show());
		} else {
			JMenuItem about = new JMenuItem("About " + appName);
			about.addActionListener(e -> show());
			menu.add(about);
		}
	}

	public void show() {
		// the application menu may still work while the dialog is open
		if (dialog != null) {
			dialog.toFront();
			return;
		}
		JOptionPane pane = createPane();
		dialog = pane.createDialog(owner, "About " + appName);
		dialog.setVisible(true);
		dialog.dispose();
		dialog = null;
	}

	private JOptionPane createPane() {
		JButton ok = new JButton("OK");
		ok.setFont(Theme.textFont(FONT_SIZE));
		JPanel message = new JPanel(new BorderLayout());
		message.setOpaque(false);
		message.add(new JLabel(logo), BorderLayout.NORTH);
		message.add(createText(), BorderLayout.CENTER);
		JOptionPane pane = new JOptionPane(message, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION,
				null, new Object[] { ok }, ok);
		ok.addActionListener(e -> pane.setValue(ok));
		return pane;
	}

	/** Create the credits. */
	private JEditorPane createText() {
		JEditorPane text = new JEditorPane("text/html", TEXT.formatted(version, attribution));
		text.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
		text.setFont(Theme.textFont(FONT_SIZE));
		text.setEditable(false);
		text.setOpaque(false);
		text.addHyperlinkListener(e -> {
			if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED)
				openLink(URI.create(e.getDescription()));
		});
		return text;
	}

	/** Start a new message in the user's email app, or open a page in their browser. */
	private static void openLink(URI link) {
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
