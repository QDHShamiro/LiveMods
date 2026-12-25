package mod.c;

import java.util.List;

public interface Counting extends Marked {
	int modC$count();

	void modC$setCount(int count);

	List<String> modC$notes();

	Counting modC$self();

	@Override
	default String markName() {
		return "counting " + modC$count();
	}
}
