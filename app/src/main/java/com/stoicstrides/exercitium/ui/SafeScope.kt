package com.stoicstrides.exercitium.ui

import com.stoicstrides.exercitium.data.StorageTrouble
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The usual scope for a view model, except that a full phone gets a message instead of closing the app. */
internal fun safeScope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + StorageTrouble.handler)
