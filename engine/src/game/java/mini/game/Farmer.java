package mini.game;

public class Farmer {
	public String look(Object thing) {
		if (!(thing instanceof Growable)) return "stone";
		Growable plant = (Growable) thing;
		return plant.kind() + " " + plant.canGrow();
	}
}
