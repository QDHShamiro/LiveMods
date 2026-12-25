package dev.qdhshamiro.livemods.engine.boost;

/** This mod can only join with a restart, or not at all. The message says why in words a player understands. */
public final class NotLiveException extends Exception {
	private static final long serialVersionUID = 1L;
	private final boolean fits;

	public NotLiveException(String reason) {
		this(reason, null);
	}

	public NotLiveException(String reason, Throwable cause) {
		this(reason, cause, true);
	}

	private NotLiveException(String reason, Throwable cause, boolean fits) {
		super(reason, cause);
		this.fits = fits;
	}

	/** Not even a restart helps. If its jar stayed, the next start could fail. */
	public static NotLiveException never(String reason, Throwable cause) {
		return new NotLiveException(reason, cause, false);
	}

	/** Whether the mod runs after a restart. */
	public boolean fits() {
		return fits;
	}
}
