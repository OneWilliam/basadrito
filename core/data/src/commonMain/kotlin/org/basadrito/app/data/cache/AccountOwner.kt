package org.basadrito.app.data.cache

import org.basadrito.app.domain.auth.AccountId

/** Local account that owns stored data; external identities never form its storage key. */
data class AccountOwner(val id: AccountId)
