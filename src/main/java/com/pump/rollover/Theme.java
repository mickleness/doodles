package com.pump.rollover;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.AttributedString;
import java.util.List;
import java.util.regex.Pattern;

/** Colors, fonts and painting shared by every part of Rollover, and by other games. */
public final class Theme {
	public static final Color BACKGROUND = new Color(0x121213);
	public static final Color TEXT = Color.white;
	public static final Color DIM_TEXT = new Color(0x9A9A9C);
	public static final Color EMPTY_BORDER = new Color(0x3A3A3C);
	static final Color TYPED_BORDER = new Color(0x7A7A7D);
	public static final Color KEY = new Color(0x818384);
	/** The background of letters that aren't in the word. */
	static final Color ABSENT = new Color(0x3A3A3C);

	/** The colors that the rounds of a game cycle through. */
	static final List<Color> ROUND_COLORS = List.of(new Color(0xFFB5B5), new Color(0xFFDD55), new Color(0x00CCFF),
			new Color(0x66D166), new Color(0xB899FF));

	/** How thick the frame around a partially correct letter is. */
	private static final double FRAME_WIDTH = 3;
	private static final double DASHED_WIDTH = 2;
	private static final double DASH_LENGTH = 6;

	private static final Pattern CAPITALIZED_WORD = Pattern.compile("\\b[A-Z]{5}\\b");

	/** The font for the letters on the board. */
	private static final Font LETTER_FONT = readFont("Blinker-Bold.ttf");
	private static final Font KEY_FONT = readFont("FjallaOne-Regular.ttf");
	private static final Font DISPLAY_FONT = readFont("ChangaOne-Regular.ttf");
	private static final Font TEXT_FONT = readFont("Blinker-Regular.ttf");

	static {
		// HTML looks fonts up by name, so it can only use fonts that are registered
		GraphicsEnvironment environment = GraphicsEnvironment.getLocalGraphicsEnvironment();
		environment.registerFont(TEXT_FONT);
		environment.registerFont(LETTER_FONT);
	}

	private Theme() {
	}

	/** Return the color for letters that are in the word. The first round is 0. */
	public static Color getRoundColor(int round) {
		return ROUND_COLORS.get((round + 1) % ROUND_COLORS.size());
	}

	/** Return black or white, whichever has more contrast with a background. */
	public static Color getContrastingColor(Color background) {
		double luminance = 0.2126 * toLinear(background.getRed()) + 0.7152 * toLinear(background.getGreen())
				+ 0.0722 * toLinear(background.getBlue());
		// these are the WCAG contrast ratios
		double white = 1.05 / (luminance + 0.05);
		double black = (luminance + 0.05) / 0.05;
		return white > black ? Color.white : Color.black;
	}

	private static double toLinear(int component) {
		double c = component / 255.0;
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	/** Return the color for a letter on a marked tile or key. */
	static Color getLetterColor(Mark mark, Color color) {
		return mark == Mark.CORRECT ? getContrastingColor(color) : TEXT;
	}

	/**
	 * Paint a marked tile or key: filled with its color if the letter is correct,
	 * framed with it if the letter is in the wrong place, or gray if it's absent.
	 *
	 * @param visible the only part to paint, or null to paint everything.
	 */
	static void paintTile(Graphics2D g, RoundRectangle2D shape, Mark mark, Color color, Shape visible) {
		g.setColor(switch (mark) {
			case CORRECT -> color;
			case PRESENT -> BACKGROUND;
			case ABSENT -> ABSENT;
		});
		g.fill(intersect(shape, visible));
		if (mark == Mark.PRESENT) {
			Area frame = new Area(shape);
			double arc = Math.max(0, shape.getArcWidth() - 2 * FRAME_WIDTH);
			frame.subtract(new Area(new RoundRectangle2D.Double(shape.getX() + FRAME_WIDTH,
					shape.getY() + FRAME_WIDTH, shape.getWidth() - 2 * FRAME_WIDTH,
					shape.getHeight() - 2 * FRAME_WIDTH, arc, arc)));
			g.setColor(color);
			g.fill(intersect(frame, visible));
		}
	}

	/** Paint a dashed outline in a tile whose letter can't be correct. */
	static void paintDashedOutline(Graphics2D g, RoundRectangle2D shape, Color color) {
		double inset = DASHED_WIDTH / 2;
		double arc = Math.max(0, shape.getArcWidth() - DASHED_WIDTH);
		RoundRectangle2D outline = new RoundRectangle2D.Double(shape.getX() + inset, shape.getY() + inset,
				shape.getWidth() - DASHED_WIDTH, shape.getHeight() - DASHED_WIDTH, arc, arc);
		// adjust the dashes so a whole number of them fit
		double perimeter = 2 * (outline.getWidth() + outline.getHeight()) - (4 - Math.PI) * arc;
		float dash = (float) (perimeter / (2 * Math.round(perimeter / (2 * DASH_LENGTH))));
		g.setColor(color);
		g.setStroke(new BasicStroke((float) DASHED_WIDTH, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10,
				new float[] { dash }, 0));
		g.draw(outline);
	}

	private static Shape intersect(Shape shape, Shape visible) {
		if (visible == null)
			return shape;
		Area area = new Area(shape);
		area.intersect(new Area(visible));
		return area;
	}

	/** Return the font for the letters on the board. */
	public static Font letterFont(double size) {
		return LETTER_FONT.deriveFont((float) size);
	}

	/** Return the font for the keyboard. */
	static Font keyFont(double size) {
		return KEY_FONT.deriveFont((float) size);
	}

	/** Return the heavy font for things that should stand out, such as titles and big buttons. */
	public static Font displayFont(double size) {
		return DISPLAY_FONT.deriveFont((float) size);
	}

	/** Return the font for ordinary text. In HTML, bold text uses Blinker Bold. */
	public static Font textFont(double size) {
		return TEXT_FONT.deriveFont((float) size);
	}

	/** Return text where every word in a message that's in capitals has its own font. */
	static AttributedString emphasizeWords(String message, Font font, Font wordFont) {
		AttributedString text = new AttributedString(message);
		text.addAttribute(TextAttribute.FONT, font);
		CAPITALIZED_WORD.matcher(message).results()
				.forEach(match -> text.addAttribute(TextAttribute.FONT, wordFont, match.start(), match.end()));
		return text;
	}

	private static Font readFont(String resource) {
		try (InputStream in = Theme.class.getResourceAsStream(resource)) {
			if (in == null)
				throw new IllegalStateException("missing resource: " + resource);
			return Font.createFont(Font.TRUETYPE_FONT, in);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (FontFormatException e) {
			throw new IllegalStateException("unreadable font: " + resource, e);
		}
	}

	public static void antialias(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
	}

	/** Paint text centered in a rectangle using the current font and color. */
	public static void paintCentered(Graphics2D g, String text, Rectangle2D r) {
		double x = r.getCenterX() - g.getFontMetrics().getStringBounds(text, g).getWidth() / 2;
		// center the capitals, because a font's ascent can include a lot of empty space
		double capHeight = g.getFont().createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
		double y = r.getCenterY() + capHeight / 2;
		g.drawString(text, (float) x, (float) y);
	}
}
