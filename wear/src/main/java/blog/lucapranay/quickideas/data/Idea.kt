package blog.lucapranay.quickideas.data

/**
 * One recorded idea on the watch. [ready] becomes true once the user has chosen Keep
 * (and possibly tags); only ready ideas travel to the phone.
 */
data class Idea(
    val id: String,
    val createdAtMillis: Long,
    val durationMillis: Long,
    val tags: List<String>,
    val ready: Boolean,
)

val DEFAULT_TAGS = listOf(
    "Family & Home", "Ideas", "Journal", "Work", "Reminders", "Tasks",
)
