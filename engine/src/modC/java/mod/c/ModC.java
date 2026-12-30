package mod.c;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import mini.game.Body;
import mini.game.Cellar;
import mini.game.Room;
import mod.c.mixin.RoomAccess;
import mod.c.mixin.bank.BankAccess;

/** Uses what its mixins add in all the ways a mod does. This class is loaded after the mixins have joined. */
public final class ModC {
	/** Really has the interface. */
	private static final class Own implements Counting {
		private int count = 70;

		@Override
		public int modC$count() {
			return count;
		}

		@Override
		public void modC$setCount(int count) {
			this.count = count;
		}

		@Override
		public List<String> modC$notes() {
			return List.of();
		}

		@Override
		public Counting modC$self() {
			return this;
		}
	}

	/** Has its own version of an added method. */
	private static final class Attic extends Room {
		public int modC$count() {
			return 1000;
		}
	}

	/** Set when the mod starts. */
	public static String greeting;

	private ModC() {
	}

	public static int count(Object room) {
		return ((Counting) room).modC$count();
	}

	public static void setCount(Object room, int count) {
		((Counting) room).modC$setCount(count);
	}

	public static List<String> notes(Room room) {
		return ((Counting) room).modC$notes();
	}

	public static String mark(Object room) {
		return ((Marked) room).mark();
	}

	public static boolean isCounting(Object thing) {
		return thing instanceof Counting;
	}

	public static String pattern(Object thing) {
		return thing instanceof Counting counting ? "counts " + counting.modC$count() : "no";
	}

	public static List<Integer> lambdas(List<Room> rooms) {
		Function<Counting, Integer> count = Counting::modC$count;
		return rooms.stream().map(room -> (Counting) room).map(Counting::modC$self).sorted(Comparator.comparing(count)).map(count).toList();
	}

	public static Supplier<Integer> bound(Room room) {
		return ((Counting) room)::modC$count;
	}

	public static int array(Room... rooms) {
		Counting[] all = Stream.of(rooms).map(Counting.class::cast).toArray(Counting[]::new);
		return sum(all) + sum((Counting) rooms[0], new Own());
	}

	public static int plainArray(Room... rooms) {
		Counting[] all = new Counting[rooms.length];
		for (int i = 0; i < rooms.length; i++) all[i] = (Counting) rooms[i];
		return sum(all) + sum((Counting) rooms[0], new Own());
	}

	private static int sum(Counting... all) {
		int sum = 0;
		for (Counting each : all) sum += each.modC$count();
		return sum;
	}

	public static List<String> mixed(Room room) {
		List<String> marks = new ArrayList<>();
		for (Counting each : List.of((Counting) room, new Own(), (Counting) new Cellar())) marks.add(each.mark());
		return marks;
	}

	public static int overridden() {
		return count(new Attic());
	}

	public static String access(Room room) {
		RoomAccess access = (RoomAccess) room;
		access.setSize(access.getSize() + 1);
		return access.getSize() + " " + access.callSecret(3);
	}

	public static int made() {
		return RoomAccess.getMade();
	}

	public static String create(String owner) {
		Room room = RoomAccess.create(owner);
		return room.later().get();
	}

	public static Room copy(Room room) {
		return room;
	}

	public static String body(Body body) {
		return body.describe();
	}

	public static int doubled(int coins) {
		return BankAccess.callDoubled(coins);
	}
}
