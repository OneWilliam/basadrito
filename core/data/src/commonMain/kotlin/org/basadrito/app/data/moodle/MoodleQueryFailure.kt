package org.basadrito.app.data.moodle

/** Only known, non-user-provided identifiers are allowed into diagnostics. */
internal fun safeMoodleCode(code: String?): String =
    when (code?.lowercase()) {
        "errorconversationdoesnotexist" -> "errorconversationdoesnotexist"
        "invalidtoken" -> "invalidtoken"
        "requireloginerror" -> "requireloginerror"
        "notloggedin" -> "notloggedin"
        "nopermissions" -> "nopermissions"
        "invalidparameter" -> "invalidparameter"
        "invalidrecord" -> "invalidrecord"
        "accessexception" -> "accessexception"
        "1" -> "1"
        "2" -> "2"
        else -> "other"
    }

class MoodleQueryFailure internal constructor(val safeCode: String) :
    IllegalStateException("Moodle rechazó la consulta.")

enum class MoodleWarningItem {
    COURSE,
    MODULE,
    ASSIGNMENT,
}

data class MoodleWarningTarget(val item: MoodleWarningItem, val id: Long)

class MoodleWarningsFailure
internal constructor(
    val count: Int,
    val safeCode: String,
    val safeItem: String,
    val targets: List<MoodleWarningTarget>,
) : IllegalStateException("Moodle devolvió advertencias.")
