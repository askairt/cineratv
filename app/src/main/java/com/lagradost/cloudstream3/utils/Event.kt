package com.lagradost.cloudstream3.utils

/** Simple observable event, compatible with extensions that use `Event<T>`. */
class Event<T> {
    private val observers = mutableSetOf<(T) -> Unit>()
    val size: Int get() = observers.size

    operator fun plusAssign(observer: (T) -> Unit) {
        synchronized(observers) { observers.add(observer) }
    }

    operator fun minusAssign(observer: (T) -> Unit) {
        synchronized(observers) { observers.remove(observer) }
    }

    operator fun invoke(value: T) {
        // Snapshot first: observers may add or remove themselves, and running
        // arbitrary callbacks while holding the lock could deadlock.
        val snapshot = synchronized(observers) { observers.toList() }
        snapshot.forEach { it(value) }
    }
}

class EmptyEvent {
    private val observers = mutableSetOf<Runnable>()
    val size: Int get() = observers.size

    operator fun plusAssign(observer: Runnable) {
        synchronized(observers) { observers.add(observer) }
    }

    operator fun minusAssign(observer: Runnable) {
        synchronized(observers) { observers.remove(observer) }
    }

    operator fun invoke() {
        val snapshot = synchronized(observers) { observers.toList() }
        snapshot.forEach { it.run() }
    }
}