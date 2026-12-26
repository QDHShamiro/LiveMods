package mod.user;

import mod.again.Again;

/** Calls into another mod by the names of its classes. */
public class User {
	public static String ask() {
		return Again.version;
	}
}
