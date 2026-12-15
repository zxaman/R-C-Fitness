package com.rcfitness.app.workout

import java.util.concurrent.CopyOnWriteArraySet

/** In-process invalidation signal between the foreground service and Capacitor bridge. */
internal object WorkoutTrackingEvents {
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun publishStateChanged() {
        listeners.forEach { listener -> listener() }
    }
}
