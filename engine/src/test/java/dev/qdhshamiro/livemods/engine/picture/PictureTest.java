package dev.qdhshamiro.livemods.engine.picture;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PictureTest {
	private static byte[] file(String name) throws IOException {
		try (InputStream in = PictureTest.class.getResourceAsStream("/pictures/" + name)) {
			return in.readAllBytes();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"smooth", "few-colors", "noise"})
	void readsTheSameFromBothFormats(String name) throws IOException {
		Picture png = Picture.read(file(name + ".png"));
		Picture webP = Picture.read(file(name + ".webp"));
		assertEquals(61, webP.width());
		assertEquals(47, webP.height());
		assertArrayEquals(png.argb(), webP.argb());
	}

	@Test
	void keepsGrayAsItIs() throws IOException {
		assertEquals(0xff646464, Picture.read(file("gray.png")).argb()[7]);
	}

	@Test
	void refusesTheRest() {
		assertThrows(IOException.class, () -> Picture.read(file("lossy.webp")));
		assertThrows(IOException.class, () -> Picture.read(new byte[0]));
		assertThrows(IOException.class, () -> Picture.read("<html>".getBytes()));
	}

	@Test
	void survivesBrokenFiles() throws IOException {
		byte[] good = file("smooth.webp");
		Random random = new Random(7);
		int refused = 0;
		for (int i = 0; i < 3000; i++) {
			byte[] broken = Arrays.copyOf(good, random.nextInt(4) == 0 ? random.nextInt(good.length) : good.length);
			for (int j = 0; j < 3 && broken.length > 0; j++) broken[random.nextInt(Math.min(broken.length, 80))] = (byte) random.nextInt();
			try {
				Picture.read(broken);
			} catch (IOException e) {
				refused++;
			}
		}
		assertEquals(true, refused > 1000);
	}

	@Test
	void makesIconsSmallerWithoutHardEdges() {
		Picture picture = new Picture(4, 2, new int[] {1, 0xff000000, 0xffffffff, 1, 1, 0xffffffff, 0xff000000, 1});
		assertArrayEquals(new int[] {0xff7f7f7f}, picture.square(1).argb());
		assertArrayEquals(new int[] {0xff000000, 0xffffffff, 0xffffffff, 0xff000000}, picture.square(2).argb());
		assertEquals(0xffffffff, picture.square(4).argb()[2]);
		assertArrayEquals(new int[] {0xffff0000}, new Picture(1, 2, new int[] {0xffff0000, 0x0000ff00}).square(1).argb());
		assertArrayEquals(new int[] {0x7fff0000}, new Picture(2, 2, new int[] {0xffff0000, 0x0000ff00, 0xffff0000, 0x0000ff00}).square(1).argb());
	}
}
