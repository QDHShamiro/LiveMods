package dev.qdhshamiro.livemods.engine.picture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/** Reads lossless WebP, the format most icons on Modrinth have and Java does not know. Follows RFC 9649. */
final class WebP {
	private static final int LITERALS = 256;
	private static final int LENGTHS = 24;
	private static final int DISTANCES = 40;
	private static final int BLACK = 0xff000000;
	private static final int[] LENGTH_ORDER = {17, 18, 0, 1, 2, 3, 4, 5, 16, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
	/** Pixels close by have short names: how far to the left and how far up, in turn. */
	private static final byte[] NEAR = {
			0, 1, 1, 0, 1, 1, -1, 1, 0, 2, 2, 0, 1, 2, -1, 2, 2, 1, -2, 1, 2, 2, -2, 2, 0, 3, 3, 0, 1, 3, -1, 3, 3, 1, -3, 1, 2, 3, -2, 3,
			3, 2, -3, 2, 0, 4, 4, 0, 1, 4, -1, 4, 4, 1, -4, 1, 3, 3, -3, 3, 2, 4, -2, 4, 4, 2, -4, 2, 0, 5, 3, 4, -3, 4, 4, 3, -4, 3, 5, 0,
			1, 5, -1, 5, 5, 1, -5, 1, 2, 5, -2, 5, 5, 2, -5, 2, 4, 4, -4, 4, 3, 5, -3, 5, 5, 3, -5, 3, 0, 6, 6, 0, 1, 6, -1, 6, 6, 1, -6, 1,
			2, 6, -2, 6, 6, 2, -6, 2, 4, 5, -4, 5, 5, 4, -5, 4, 3, 6, -3, 6, 6, 3, -6, 3, 0, 7, 7, 0, 1, 7, -1, 7, 5, 5, -5, 5, 7, 1, -7, 1,
			4, 6, -4, 6, 6, 4, -6, 4, 2, 7, -2, 7, 7, 2, -7, 2, 3, 7, -3, 7, 7, 3, -7, 3, 5, 6, -5, 6, 6, 5, -6, 5, 8, 0, 4, 7, -4, 7, 7, 4,
			-7, 4, 8, 1, 8, 2, 6, 6, -6, 6, 8, 3, 5, 7, -5, 7, 7, 5, -7, 5, 8, 4, 6, 7, -6, 7, 7, 6, -7, 6, 8, 5, 7, 7, -7, 7, 8, 6, 8, 7};

	private interface Step {
		int[] undo(int[] pixels);
	}

	/** A code where frequent symbols are shorter. */
	private final class Code {
		private final int[] count = new int[16];
		private final int[] symbols;

		Code(int[] lengths) throws IOException {
			for (int length : lengths) count[length]++;
			count[0] = 0;
			int[] next = new int[17];
			for (int length = 1; length < 16; length++) next[length + 1] = next[length] + count[length];
			symbols = new int[next[16]];
			for (int symbol = 0; symbol < lengths.length; symbol++) if (lengths[symbol] > 0) symbols[next[lengths[symbol]]++] = symbol;
			if (symbols.length == 0) throw new IOException("Broken WebP");
		}

		int read() throws IOException {
			if (symbols.length == 1) return symbols[0];
			int code = 0;
			int first = 0;
			int index = 0;
			for (int length = 1; length < 16; length++) {
				code |= bits(1);
				if (code - first < count[length]) return symbols[index + code - first];
				index += count[length];
				first = first + count[length] << 1;
				code <<= 1;
			}
			throw new IOException("Broken WebP");
		}
	}

	private final byte[] file;
	private long at;
	private final long end;

	private WebP(byte[] file, int start, int length) {
		this.file = file;
		at = start * 8L;
		end = (start + (long) length) * 8;
	}

	static boolean isWebP(byte[] file) {
		return file.length > 20 && ByteBuffer.wrap(file).getInt() == 0x52494646 && ByteBuffer.wrap(file).getInt(8) == 0x57454250;
	}

	static Picture read(byte[] file) throws IOException {
		ByteBuffer parts = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		for (long part = 12; part + 8 <= file.length;) {
			int length = parts.getInt((int) part + 4);
			if (length < 0 || part + 8 + length > file.length) break;
			if (parts.getInt((int) part) == 0x4c385056) return new WebP(file, (int) part + 8, length).picture();
			part += 8L + length + (length & 1);
		}
		throw new IOException("Not a lossless WebP");
	}

	private Picture picture() throws IOException {
		if (bits(8) != 0x2f) throw new IOException("Broken WebP");
		int width = bits(14) + 1;
		int height = bits(14) + 1;
		Picture.check(width, height);
		boolean hasAlpha = bits(1) == 1;
		bits(3);
		Deque<Step> steps = new ArrayDeque<>();
		int packed = width;
		while (bits(1) == 1) {
			int at = packed;
			switch (bits(2)) {
				case 0 -> {
					int size = bits(3) + 2;
					int[] modes = image(parts(at, size), parts(height, size));
					steps.push(pixels -> unpredict(pixels, at, modes, size));
				}
				case 1 -> {
					int size = bits(3) + 2;
					int[] factors = image(parts(at, size), parts(height, size));
					steps.push(pixels -> mixColors(pixels, at, factors, size));
				}
				case 2 -> steps.push(WebP::addGreen);
				default -> {
					int[] colors = image(bits(8) + 1, 1);
					for (int i = 1; i < colors.length; i++) colors[i] = add(colors[i], colors[i - 1]);
					int shift = colors.length <= 2 ? 3 : colors.length <= 4 ? 2 : colors.length <= 16 ? 1 : 0;
					packed = parts(at, shift);
					steps.push(pixels -> lookUp(pixels, at, height, colors, shift));
				}
			}
		}
		int cache = cacheSize();
		int size = 0;
		int[] groups = {};
		if (bits(1) == 1) {
			size = bits(3) + 2;
			groups = image(parts(packed, size), parts(height, size));
			for (int i = 0; i < groups.length; i++) groups[i] = groups[i] >> 8 & 0xffff;
		}
		int[] pixels = pixels(packed, height, cache, groups, size);
		for (Step step : steps) pixels = step.undo(pixels);
		if (!hasAlpha) for (int i = 0; i < pixels.length; i++) pixels[i] |= BLACK;
		return new Picture(width, height, pixels);
	}

	private static int parts(int length, int bits) {
		return length + (1 << bits) - 1 >> bits;
	}

	private int bits(int count) throws IOException {
		if (at + count > end) throw new IOException("Broken WebP");
		int value = 0;
		for (int i = 0; i < count; i++, at++) value |= (file[(int) (at >> 3)] >> (at & 7) & 1) << i;
		return value;
	}

	private int cacheSize() throws IOException {
		if (bits(1) == 0) return 0;
		int size = bits(4);
		if (size < 1 || size > 11) throw new IOException("Broken WebP");
		return size;
	}

	/** A small picture that only helps to read the large one. */
	private int[] image(int width, int height) throws IOException {
		return pixels(width, height, cacheSize(), new int[0], 0);
	}

	private int[] pixels(int width, int height, int cacheBits, int[] groups, int groupSize) throws IOException {
		Code[][] codes = new Code[Arrays.stream(groups).max().orElse(0) + 1][];
		for (int i = 0; i < codes.length; i++) {
			codes[i] = new Code[] {code(LITERALS + LENGTHS + (cacheBits == 0 ? 0 : 1 << cacheBits)), code(LITERALS), code(LITERALS), code(LITERALS), code(DISTANCES)};
		}
		int[] pixels = new int[width * height];
		int[] cache = new int[1 << cacheBits];
		int groupsInRow = parts(width, groupSize);
		for (int i = 0; i < pixels.length;) {
			Code[] group = codes[groups.length == 0 ? 0 : groups[(i / width >> groupSize) * groupsInRow + (i % width >> groupSize)]];
			int symbol = group[0].read();
			int from = i;
			if (symbol < LITERALS) {
				int red = group[1].read();
				int blue = group[2].read();
				pixels[i++] = group[3].read() << 24 | red << 16 | symbol << 8 | blue;
			} else if (symbol < LITERALS + LENGTHS) {
				int length = number(symbol - LITERALS);
				int distance = distance(number(group[4].read()), width);
				if (distance > i || length > pixels.length - i) throw new IOException("Broken WebP");
				for (int last = i + length; i < last; i++) pixels[i] = pixels[i - distance];
			} else {
				pixels[i++] = cache[symbol - LITERALS - LENGTHS];
			}
			if (cacheBits > 0) for (; from < i; from++) cache[0x1e35a7bd * pixels[from] >>> 32 - cacheBits] = pixels[from];
		}
		return pixels;
	}

	private int number(int prefix) throws IOException {
		if (prefix < 4) return prefix + 1;
		int more = prefix - 2 >> 1;
		return (2 + (prefix & 1) << more) + bits(more) + 1;
	}

	private static int distance(int number, int width) {
		if (number > NEAR.length / 2) return number - NEAR.length / 2;
		return Math.max(1, NEAR[number * 2 - 2] + NEAR[number * 2 - 1] * width);
	}

	private Code code(int symbols) throws IOException {
		int[] lengths = new int[symbols];
		if (bits(1) == 1) {
			boolean two = bits(1) == 1;
			int symbol = bits(bits(1) == 1 ? 8 : 1);
			int other = two ? bits(8) : symbol;
			if (Math.max(symbol, other) >= symbols) throw new IOException("Broken WebP");
			lengths[symbol] = 1;
			lengths[other] = 1;
			return new Code(lengths);
		}
		int[] ofLengths = new int[LENGTH_ORDER.length];
		int count = 4 + bits(4);
		for (int i = 0; i < count; i++) ofLengths[LENGTH_ORDER[i]] = bits(3);
		Code code = new Code(ofLengths);
		int left = bits(1) == 1 ? 2 + bits(2 + 2 * bits(3)) : symbols;
		int last = 8;
		for (int i = 0; i < symbols && left > 0; left--) {
			int length = code.read();
			if (length < 16) {
				lengths[i++] = length;
				if (length > 0) last = length;
				continue;
			}
			int times = length == 16 ? 3 + bits(2) : length == 17 ? 3 + bits(3) : 11 + bits(7);
			if (times > symbols - i) throw new IOException("Broken WebP");
			Arrays.fill(lengths, i, i += times, length == 16 ? last : 0);
		}
		return new Code(lengths);
	}

	private static int[] addGreen(int[] pixels) {
		for (int i = 0; i < pixels.length; i++) {
			int green = pixels[i] >> 8 & 0xff;
			pixels[i] = add(pixels[i], green << 16 | green);
		}
		return pixels;
	}

	private static int[] mixColors(int[] pixels, int width, int[] factors, int size) {
		int row = parts(width, size);
		for (int i = 0; i < pixels.length; i++) {
			int factor = factors[(i / width >> size) * row + (i % width >> size)];
			int pixel = pixels[i];
			int red = (pixel >> 16) + share(factor, pixel >> 8) & 0xff;
			int blue = pixel + share(factor >> 8, pixel >> 8) + share(factor >> 16, red) & 0xff;
			pixels[i] = pixel & 0xff00ff00 | red << 16 | blue;
		}
		return pixels;
	}

	private static int share(int factor, int color) {
		return (byte) factor * (byte) color >> 5;
	}

	private static int[] lookUp(int[] packed, int width, int height, int[] colors, int shift) {
		int[] pixels = new int[width * height];
		int bits = 8 >> shift;
		int row = parts(width, shift);
		for (int i = 0; i < pixels.length; i++) {
			int x = i % width;
			int index = (packed[i / width * row + (x >> shift)] >> 8 & 0xff) >> (x & (1 << shift) - 1) * bits & (1 << bits) - 1;
			pixels[i] = index < colors.length ? colors[index] : 0;
		}
		return pixels;
	}

	private static int[] unpredict(int[] pixels, int width, int[] modes, int size) {
		int row = parts(width, size);
		for (int i = 0; i < pixels.length; i++) {
			int x = i % width;
			int guess = i == 0 ? BLACK : i < width ? pixels[i - 1] : x == 0 ? pixels[i - width] : predict(modes[(i / width >> size) * row + (x >> size)] >> 8 & 15, pixels, i, width);
			pixels[i] = add(pixels[i], guess);
		}
		return pixels;
	}

	private static int predict(int mode, int[] pixels, int i, int width) {
		int left = pixels[i - 1];
		int top = pixels[i - width];
		int topRight = pixels[i - width + 1];
		int topLeft = pixels[i - width - 1];
		return switch (mode) {
			case 1 -> left;
			case 2 -> top;
			case 3 -> topRight;
			case 4 -> topLeft;
			case 5 -> middle(middle(left, topRight), top);
			case 6 -> middle(left, topLeft);
			case 7 -> middle(left, top);
			case 8 -> middle(topLeft, top);
			case 9 -> middle(top, topRight);
			case 10 -> middle(middle(left, topLeft), middle(top, topRight));
			case 11 -> difference(top, topLeft) < difference(left, topLeft) ? left : top;
			case 12 -> beyond(left, top, topLeft, 1);
			case 13 -> beyond(middle(left, top), middle(left, top), topLeft, 2);
			default -> BLACK;
		};
	}

	/** Each of the four colors for itself, without a carry. */
	private static int add(int a, int b) {
		return (a & 0xff00ff00) + (b & 0xff00ff00) & 0xff00ff00 | (a & 0xff00ff) + (b & 0xff00ff) & 0xff00ff;
	}

	private static int middle(int a, int b) {
		return (((a ^ b) & 0xfefefefe) >>> 1) + (a & b);
	}

	private static int difference(int a, int b) {
		int sum = 0;
		for (int shift = 0; shift < 32; shift += 8) sum += Math.abs((a >> shift & 0xff) - (b >> shift & 0xff));
		return sum;
	}

	private static int beyond(int from, int a, int b, int divisor) {
		int result = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			int color = (from >> shift & 0xff) + ((a >> shift & 0xff) - (b >> shift & 0xff)) / divisor;
			result |= Math.max(0, Math.min(255, color)) << shift;
		}
		return result;
	}
}
