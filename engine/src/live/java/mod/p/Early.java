package mod.p;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.spongepowered.asm.mixin.Mixins;

/** Does not name its mixins to the loader but gives them to Mixin itself. */
public class Early implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		Mixins.addConfiguration("mod-p.mixins.json");
	}
}
