package org.basadrito.app.notifications

import org.basadrito.app.domain.academic.AcademicTerm
import org.basadrito.app.domain.academic.InstitutionalAcademicCalendar

/** Follow the verified institutional calendar, not the order or count of Moodle courses. */
internal fun gradeNotificationPeriod(
    institutionDate: String,
    terms: List<AcademicTerm> = InstitutionalAcademicCalendar.terms,
): String? =
    terms.singleOrNull { institutionDate in it.startsOn..it.endsOn }?.id
