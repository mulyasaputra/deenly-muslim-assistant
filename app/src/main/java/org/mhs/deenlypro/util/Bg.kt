package org.mhs.deenlypro.util

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Tiny background-work helper (no extra dependencies). */
object Bg {
    private val pool: ExecutorService = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun io(block: () -> Unit) {
        pool.execute {
            try {
                block()
            } catch (_: Throwable) {
                // Background tasks must never crash the app.
            }
        }
    }

    /** Runs [work] on a worker thread, then delivers the result (or error) on the main thread. */
    fun <T> load(work: () -> T, done: (T?, Throwable?) -> Unit) {
        pool.execute {
            var value: T? = null
            var error: Throwable? = null
            try {
                value = work()
            } catch (t: Throwable) {
                error = t
            }
            main.post { done(value, error) }
        }
    }

    fun post(block: () -> Unit) {
        main.post(block)
    }
}
