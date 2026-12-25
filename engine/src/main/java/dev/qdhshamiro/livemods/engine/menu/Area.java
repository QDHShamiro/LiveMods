package dev.qdhshamiro.livemods.engine.menu;

record Area(float x, float y, float width, float height) {
	float right() {
		return x + width;
	}

	float bottom() {
		return y + height;
	}

	float middle() {
		return y + height / 2;
	}

	boolean contains(float px, float py) {
		return px >= x && px < right() && py >= y && py < bottom();
	}

	Area inset(float by) {
		return new Area(x + by, y + by, width - 2 * by, height - 2 * by);
	}

	Area withoutTop(float by) {
		return new Area(x, y + by, width, height - by);
	}

	Area withoutLeft(float by) {
		return new Area(x + by, y, width - by, height);
	}

	Area withoutRight(float by) {
		return new Area(x, y, width - by, height);
	}

	Area common(Area other) {
		float left = Math.max(x, other.x);
		float top = Math.max(y, other.y);
		return new Area(left, top, Math.max(0, Math.min(right(), other.right()) - left), Math.max(0, Math.min(bottom(), other.bottom()) - top));
	}
}
