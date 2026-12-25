package mod.e;

import mod.f.Shelf;
import net.fabricmc.api.ClientModInitializer;

public class ClientE implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		Shelf.THINGS.add("client of e");
	}
}
