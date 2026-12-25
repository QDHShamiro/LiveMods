package dev.qdhshamiro.livemods.engine.menu;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** What the player did since the last frame. The game reports it, the menu takes it. */
public final class Input {
	public enum Key {
		ENTER, ESCAPE, TAB, BACKSPACE, DELETE, LEFT, RIGHT, UP, DOWN, HOME, END, PAGE_UP, PAGE_DOWN, PASTE, UNDO, FIND
	}

	/** @param button 0 is left, 1 is right */
	record Press(float x, float y, int button) {
	}

	record Stroke(Key key, boolean shift, boolean control) {
	}

	private final Deque<Press> waiting = new ArrayDeque<>();
	private final List<Stroke> strokes = new ArrayList<>();
	private final StringBuilder typed = new StringBuilder();
	private boolean down;
	private float scrolled;

	public void press(float x, float y, int button) {
		waiting.add(new Press(x, y, button));
		if (button == 0) down = true;
	}

	public void release(int button) {
		if (button == 0) down = false;
	}

	/** @param steps of the wheel, down is negative */
	public void scroll(float steps) {
		scrolled += steps;
	}

	public void key(Key key, boolean shift, boolean control) {
		strokes.add(new Stroke(key, shift, control));
	}

	public void type(String text) {
		typed.append(text);
	}

	boolean isDown() {
		return down;
	}

	/** One for each frame, so that a click finds what the one before has opened. */
	Press takePress() {
		return waiting.poll();
	}

	float takeScroll() {
		float steps = scrolled;
		scrolled = 0;
		return steps;
	}

	List<Stroke> takeStrokes() {
		List<Stroke> all = List.copyOf(strokes);
		strokes.clear();
		return all;
	}

	String takeTyped() {
		String text = typed.toString();
		typed.setLength(0);
		return text;
	}
}
