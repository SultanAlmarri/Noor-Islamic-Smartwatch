package com.noor.app.weather

/**
 * (26 December 2026) Whether [at] is less than [keep] before [now] (seconds; or both, and [slack], in ms). A moment ahead of now is not:
 * the phone's clock has been put back since (set ahead by hand, then right again), and what was fetched or tried then would count as
 * fresh until the clock comes to it: hours, days or a year without new weather, and "no warnings in force" that nobody had asked for.
 * The [slack] is for the network's own small corrections of the clock.
 */
internal fun recent(now: Long, at: Long, keep: Long, slack: Long = 60L): Boolean = now - at < keep && at - now <= slack
