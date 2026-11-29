package com.offcalls.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Starts the identification that follows `respondToCall` on the service's scope.
 *
 * Telecom unbinds the service a few ms after `respondToCall`, and [OffCallsScreeningService.onDestroy]
 * cancels the scope. With the default start, a coroutine not yet picked up by the IO thread (cold or
 * just-unfrozen process) is cancelled before it runs — the call is lost without a log line.
 * [CoroutineStart.ATOMIC] cannot be cancelled before it starts; [work] never suspends, so once started
 * it runs to the end: one bounded 号码库 lookup plus a post (安卓开发规范 §3.3 例外).
 */
object ScreeningWork {
    fun launch(scope: CoroutineScope, work: () -> Unit): Job =
        scope.launch(start = CoroutineStart.ATOMIC) { work() }
}
