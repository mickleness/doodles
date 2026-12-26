package com.pump.rollover;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Taskbar;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JFrame;

/** Reads a game's logo. Rollover's is tiles that say "ROLL OVER". */
public class Logo {
	private Logo() {
	}

	/** Create the logo with a transparent background. This is sharp on high resolution screens. */
	static Icon createIcon(int width) {
		return createIcon(Logo.class, "icon.png", width);
	}

	/** Create a version of the logo with all of its tiles in one straight line. */
	static Icon createWordmark(int width) {
		return createIcon(Logo.class, "wordmark.png", width);
	}

	/**
	 * Create an icon that's sharp on high resolution screens.
	 *
	 * @param owner the class that the picture is next to.
	 */
	public static Icon createIcon(Class<?> owner, String resource, int width) {
		BufferedImage image = read(owner, resource);
		return new ImageIcon(new BaseMultiResolutionImage(resize(image, width), resize(image, 2 * width)));
	}

	/**
	 * Use a game's icon in the Dock or the taskbar. This is the logo on a black tile that's
	 * shaped like the icons in the Mac's Dock.
	 *
	 * @param owner the class that "dock-icon.png" is next to.
	 */
	public static void showAppIcon(JFrame frame, Class<?> owner) {
		Image icon = read(owner, "dock-icon.png");
		frame.setIconImage(icon);
		// on Mac: windows don't have icons, so this sets the one in the Dock
		if (Taskbar.isTaskbarSupported() && Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE))
			Taskbar.getTaskbar().setIconImage(icon);
	}

	private static BufferedImage resize(BufferedImage image, int width) {
		int height = Math.round((float) width * image.getHeight() / image.getWidth());
		BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = result.createGraphics();
		// this looks better than bilinear interpolation when an image is made much smaller
		g.drawImage(new ImageIcon(image.getScaledInstance(width, height, Image.SCALE_SMOOTH)).getImage(), 0, 0, null);
		g.dispose();
		return result;
	}

	private static BufferedImage read(Class<?> owner, String resource) {
		URL url = owner.getResource(resource);
		if (url == null)
			throw new IllegalStateException("missing resource: " + resource);
		try {
			return ImageIO.read(url);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
