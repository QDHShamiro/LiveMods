package mod.l;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** A library that starts the mods one by one and tidies up after them. */
public class Host implements ModInitializer {
	@Override
	public void onInitialize() {
		Visitor.STEPS.add("opened");
		FabricLoader.getInstance().getEntrypointContainers("mod-host", Guest.class).forEach(entry -> {
			Visitor.STEPS.add(entry.getProvider().getMetadata().getId());
			entry.getEntrypoint().arrive();
		});
		List<String> dirty = new ArrayList<>(List.of("cups"));
		dirty.forEach(each -> Visitor.STEPS.add("washed " + each));
	}
}
