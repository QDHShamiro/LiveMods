package mod.f;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

/** A language for other mods, the way Kotlin does it. */
public class Loud implements LanguageAdapter {
	@Override
	public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
		Shelf.THINGS.add(mod.getMetadata().getId().toUpperCase());
		return LanguageAdapter.getDefault().create(mod, value, type);
	}
}
