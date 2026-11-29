package com.offcalls.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Telecom unbinds the screening service a few ms after `respondToCall`, so `onDestroy` (which
 * cancels the scope) can run before the IO thread has picked up the identification. Seen on device:
 * a cold or just-unfrozen process lost the call silently. Once launched, the work must run.
 */
class ScreeningWorkTest {

    @Test
    fun `work still runs when the scope is cancelled before it was dispatched`() {
        val executor = Executors.newSingleThreadExecutor()
        val gate = CountDownLatch(1)
        executor.execute { gate.await() }          // keep the only worker busy → work can't start yet
        val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
        val ran = CountDownLatch(1)

        ScreeningWork.launch(scope) { ran.countDown() }
        scope.cancel()                              // onDestroy wins the race
        gate.countDown()

        assertTrue("identification was dropped", ran.await(2, TimeUnit.SECONDS))
        executor.shutdown()
    }
}
