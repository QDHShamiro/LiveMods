package mini.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One small method for every way a mixin can reach into a class. */
public class Game extends Body implements Named {
	public static int limit = 10;
	public static final List<Integer> STARTS = new ArrayList<>();

	public final List<String> log = new ArrayList<>();
	public int ticks;
	public int health = 20;
	public int[] slots = {1, 2, 3};
	public int[][] grid = {{1, 2}, {3, 4}};

	/** The game has been started, what a mod hooks in here is long over. */
	public static void main(String[] args) {
		STARTS.add(args.length);
	}

	public void tick() {
		ticks++;
	}

	public int damage(int amount) {
		return amount;
	}

	public String greet(String name) {
		return join("hi", name);
	}

	public String whisper(String name, int volume) {
		return join("psst", name);
	}

	public int measure(String text) {
		return text.length() + List.of(text).size();
	}

	public boolean isText(Object thing) {
		return thing instanceof String;
	}

	public String move(int x, long y) {
		return at(x, y);
	}

	public double reach() {
		return 3.0;
	}

	public int speed(int input) {
		return input * 2;
	}

	public int armor() {
		return 5;
	}

	public long level() {
		return base() + 1;
	}

	public String look(Body body) {
		return body.describe();
	}

	public void chat(String message) {
		write(message);
	}

	public String wrappedCall(String a, long b) {
		return mix(a, b, true);
	}

	public int wrappedField() {
		return health;
	}

	public long wrappedMethod(int a, long b) {
		return a + b;
	}

	public static String wrappedStatic(String text) {
		return text;
	}

	public void wrappedVoid() {
		ticks += 10;
	}

	public String redirectedCall(String a, long b) {
		return mix(a, b, false);
	}

	public String redirectedLocal(String a, long b) {
		return mix(a, b, false);
	}

	public String redirectedStatic(String name) {
		return join("static", name);
	}

	public String redirectedSuper() {
		return super.describe();
	}

	public int redirectedGet() {
		return health;
	}

	public void redirectedPut(int value) {
		health = value;
	}

	public int redirectedStaticGet() {
		return limit;
	}

	public int redirectedArray(int index) {
		return slots[index];
	}

	public void redirectedArraySet(int index, int value) {
		slots[index] = value;
	}

	public int redirectedLength() {
		return slots.length;
	}

	public int redirectedGrid(int x, int y) {
		return grid[x][y];
	}

	public Item redirectedNew(String name) {
		return new Item(name);
	}

	public boolean redirectedInstanceof(Object value) {
		return value instanceof Item;
	}

	public String redirectedTwice() {
		return left() + ":" + right();
	}

	public String sharedCall() {
		return mix("shared", 1, true);
	}

	public String title() {
		return "vanilla " + suffix("t");
	}

	public static int sum(int a, long b) {
		return (int) (a + b);
	}

	public String busy() {
		return "vanilla busy";
	}

	public String wrappedOverwrite() {
		return "vanilla";
	}

	private String suffix(String text) {
		return text + "!";
	}

	public int left() {
		return 1;
	}

	public int right() {
		return 2;
	}

	public long base() {
		return 40;
	}

	public void write(String message) {
		log.add(message);
	}

	public String mix(String a, long b, boolean c) {
		return a + b + c;
	}

	public String at(int x, long y) {
		return x + "/" + y;
	}

	public static String join(String a, String b) {
		return a + " " + b;
	}

	/** A mod adds its own listener here. */
	public void listen(Consumer<Listener> event) {
	}

	public <T> T ask(Supplier<T> question) {
		return question.get();
	}
}
