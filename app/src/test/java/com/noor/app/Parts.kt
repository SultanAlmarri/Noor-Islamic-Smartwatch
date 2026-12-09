package com.noor.app

/**
 * (Round 11, the owner, 9 December 2026: "use it 100%") Splitting a long test among several test classes. Gradle runs
 * test classes side by side, one process each (`forkEvery = 1`, `-PtestForks`), but one class runs on one core: a class
 * that renders a hundred screens kept a whole run waiting on it alone. Such a class is now an abstract base taking its
 * part, with one small subclass per part (`XTest1` ... `XTestN`, each its own process, so each keeps a single `@Test`
 * as DataStore needs). Each part takes every [of]-th case of the same loop, starting at [part], so all the cases still
 * run, exactly once, in parallel.
 */
internal class Part(val part: Int, val of: Int) {
    private var n = 0
    /** Whether the next case is this part's (call once per case, in the loop's order). */
    fun mine(): Boolean = n++ % of == part
}
