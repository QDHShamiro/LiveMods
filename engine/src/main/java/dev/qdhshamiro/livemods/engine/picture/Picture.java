package dev.qdhshamiro.livemods.engine.picture;

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

/** @param argb one number for each pixel, row by row from the top */
public record Picture(int width, int height, int[] argb) {
	private static final int LARGEST = 4096;

	/** Reads PNG, JPEG, GIF and the kind of WebP that icons use. */
	public static Picture read(byte[] file) throws IOException {
		if (WebP.isWebP(file)) return WebP.read(file);
		BufferedImage image;
		try {
			image = ImageIO.read(new ByteArrayInputStream(file));
		} catch (RuntimeException e) {
			throw new IOException("Broken picture", e);
		}
		if (image == null) throw new IOException("Unknown kind of picture");
		check(image.getWidth(), image.getHeight());
		boolean isGray = image.getColorModel().getColorSpace().getType() == ColorSpace.TYPE_GRAY;
		return new Picture(image.getWidth(), image.getHeight(), isGray ? gray(image) : image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
	}

	/** Java believes that gray pictures need more light than others, so they are read by hand. */
	private static int[] gray(BufferedImage image) {
		Raster raster = image.getRaster();
		int most = (1 << image.getColorModel().getComponentSize(0)) - 1;
		int[] argb = new int[image.getWidth() * image.getHeight()];
		for (int i = 0; i < argb.length; i++) {
			int x = i % image.getWidth();
			int y = i / image.getWidth();
			int alpha = raster.getNumBands() > 1 ? raster.getSample(x, y, 1) * 255 / most : 255;
			argb[i] = alpha << 24 | raster.getSample(x, y, 0) * 255 / most * 0x010101;
		}
		return argb;
	}

	static void check(int width, int height) throws IOException {
		if (width > LARGEST || height > LARGEST) throw new IOException("Picture too large");
	}

	/** @return a square with the middle of this picture. Every pixel is the average of all it stands for, so small icons stay smooth */
	public Picture square(int size) {
		int side = Math.min(width, height);
		int left = (width - side) / 2;
		int top = (height - side) / 2;
		int[] result = new int[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				result[y * size + x] = average(left + x * side / size, top + y * side / size, left + Math.max(x * side / size + 1, (x + 1) * side / size), top + Math.max(y * side / size + 1, (y + 1) * side / size));
			}
		}
		return new Picture(size, size, result);
	}

	private int average(int fromX, int fromY, int toX, int toY) {
		long alpha = 0;
		long red = 0;
		long green = 0;
		long blue = 0;
		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				int pixel = argb[y * width + x];
				int weight = pixel >>> 24;
				alpha += weight;
				red += (long) weight * (pixel >> 16 & 0xff);
				green += (long) weight * (pixel >> 8 & 0xff);
				blue += (long) weight * (pixel & 0xff);
			}
		}
		if (alpha == 0) return 0;
		return (int) (alpha / ((long) (toX - fromX) * (toY - fromY)) << 24 | red / alpha << 16 | green / alpha << 8 | blue / alpha);
	}
}
