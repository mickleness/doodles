package com.pump.rollover;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.ImageIcon;

/** The game's logo, which is tiles that say "ROLL OVER". */
class Logo {
	private Logo() {
	}

	/** Create the logo with a transparent background. This is sharp on high resolution screens. */
	static Icon createIcon(int width) {
		return createIcon("icon.png", width);
	}

	/** Create a version of the logo with all of its tiles in one straight line. */
	static Icon createWordmark(int width) {
		return createIcon("wordmark.png", width);
	}

	private static Icon createIcon(String resource, int width) {
		BufferedImage image = read(resource);
		return new ImageIcon(new BaseMultiResolutionImage(resize(image, width), resize(image, 2 * width)));
	}

	/** Return the logo on a black tile that's shaped like the icons in the Mac's Dock. */
	static Image getAppIcon() {
		return read("dock-icon.png");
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

	private static BufferedImage read(String resource) {
		URL url = Logo.class.getResource(resource);
		if (url == null)
			throw new IllegalStateException("missing resource: " + resource);
		try {
			return ImageIO.read(url);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
