package org.basadrito.app.feature.auth

import org.basadrito.app.domain.auth.PortalAccess
import org.basadrito.app.domain.auth.AccountIdentity

data class AuthUiState(
    val username: String = "",
    val moodlePassword: String = "",
    val intranetPassword: String = "",
    val isLoading: Boolean = false,
    val loadingMessage: String = "",
    val errorMessage: String? = null,
    val access: PortalAccess? = null,
    val isRestoring: Boolean = false,
    val localAccounts: List<AccountIdentity> = emptyList(),
    val accountsError: String? = null,
)
