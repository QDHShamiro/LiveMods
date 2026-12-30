package mod.self;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import mini.game.Gong;
import net.fabricmc.api.ModInitializer;

/** Looks at its start whether its own hooks work. */
public class Self implements ModInitializer {
	public static final List<String> HEARD = new ArrayList<>();

	@Override
	public void onInitialize() {
		Gong gong = new Gong();
		HEARD.add("here " + gong.hit());
		HEARD.add("there " + CompletableFuture.supplyAsync(gong::hit).join());
	}
}
