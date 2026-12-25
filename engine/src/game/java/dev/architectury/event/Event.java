package dev.architectury.event;

public interface Event<T> {
	T invoker();

	void register(T listener);
}
