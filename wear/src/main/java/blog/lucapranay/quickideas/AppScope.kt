package blog.lucapranay.quickideas

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** For short jobs that must outlive a closing screen, such as sending a kept idea to the phone. */
val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
