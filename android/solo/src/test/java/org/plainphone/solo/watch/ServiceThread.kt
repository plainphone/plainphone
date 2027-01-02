// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.watch

import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import org.robolectric.shadows.ShadowLooper

/** Waits for the service's own thread, so a slow machine sees the same as a fast one. */
internal fun PauseService.settle(main: ShadowLooper) {
    val worker = PauseService::class.java.getDeclaredField("worker").apply { isAccessible = true }.get(this) as ExecutorService
    // A pause takes two turns: one to see the app and one to confirm it.
    repeat(2) {
        main.idle()
        worker.submit { }.get(30, TimeUnit.SECONDS)
    }
    main.idle()
}
