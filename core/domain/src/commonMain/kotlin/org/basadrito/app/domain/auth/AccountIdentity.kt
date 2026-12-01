package org.basadrito.app.domain.auth

/** Stable local identity, independent of the identifiers assigned by external services. */
data class AccountId(val value: String) {
    init {
        require(value.isNotBlank())
    }
}

/** The university code is the shared institutional identity used for both portals. */
data class UniversityCode(val value: String) {
    init {
        require(value.isNotBlank() && value == value.trim())
    }
}

data class AccountIdentity(val id: AccountId, val universityCode: UniversityCode)
