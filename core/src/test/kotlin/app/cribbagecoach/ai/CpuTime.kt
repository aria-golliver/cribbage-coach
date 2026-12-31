package app.cribbagecoach.ai

import java.lang.management.ManagementFactory

/** How long [work] takes on average, not counting the time that this thread has to wait for other programs. */
fun averageMillis(times: Int, work: () -> Unit): Double {
    val threads = ManagementFactory.getThreadMXBean()
    val start = threads.currentThreadCpuTime
    repeat(times) { work() }
    return (threads.currentThreadCpuTime - start) / 1e6 / times
}
