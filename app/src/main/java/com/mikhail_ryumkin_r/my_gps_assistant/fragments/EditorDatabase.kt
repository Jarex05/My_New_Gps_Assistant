package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.job

// Cancellation does not interrupt an SQLite query already running on IO.
// Capture this view's manager and wait for its child jobs before closing it.
internal fun Fragment.closeAfterViewJobs(close: () -> Unit) {
    viewLifecycleOwner.lifecycleScope.coroutineContext.job.invokeOnCompletion { close() }
}
