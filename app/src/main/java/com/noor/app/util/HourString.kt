package com.noor.app.util

import android.content.Context
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.noor.prayer.text.SpanishHour

/** A sentence with a clock time put into it: as the resources give it, and in Spanish with the hour's own article ([SpanishHour]). */
@Composable
fun hourString(@StringRes id: Int, vararg args: Any): String = SpanishHour.set(stringResource(id, *args))
fun Resources.hourString(@StringRes id: Int, vararg args: Any): String = SpanishHour.set(getString(id, *args))
fun Context.hourString(@StringRes id: Int, vararg args: Any): String = SpanishHour.set(getString(id, *args))
