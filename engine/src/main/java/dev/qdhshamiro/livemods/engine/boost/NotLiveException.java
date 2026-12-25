package dev.qdhshamiro.livemods.engine.boost;

/** This mod can only join with a restart. The message says why in words a player understands. */
public final class NotLiveException extends Exception {
	private static final long serialVersionUID = 1L;

	public NotLiveException(String reason) {
		super(reason);
	}

	public NotLiveException(String reason, Throwable cause) {
		super(reason, cause);
	}
}
