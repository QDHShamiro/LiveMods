package dev.qdhshamiro.livemods.engine.source;

import java.io.IOException;

/** The source works, but what was asked for is not there. */
public final class NotFoundException extends IOException {
	NotFoundException(String message) {
		super(message);
	}
}
