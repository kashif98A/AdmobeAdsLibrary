package com.lib.admoblib.IntertialAds

import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A [MutableLiveData] that delivers each value once. Plain LiveData replays its last value to
 * every new observer (after rotation, or when a new screen observes), which would repeat a
 * navigation and can crash with "destination is unknown".
 */
open class SingleLiveEvent<T> : MutableLiveData<T>() {
    private val pending = AtomicBoolean(false)

    override fun observe(owner: LifecycleOwner, observer: Observer<in T>) {
        super.observe(owner) { value ->
            if (pending.compareAndSet(true, false)) observer.onChanged(value)
        }
    }

    override fun observeForever(observer: Observer<in T>) {
        super.observeForever { value ->
            if (pending.compareAndSet(true, false)) observer.onChanged(value)
        }
    }

    override fun setValue(value: T) {
        pending.set(true)
        super.setValue(value)
    }
}
