package mod.c;

public interface Resizable {
	void modC$resize(int size);

	static void resize(Object thing, int size) {
		((Resizable) thing).modC$resize(size);
	}
}
