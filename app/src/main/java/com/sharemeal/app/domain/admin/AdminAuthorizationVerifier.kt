package com.sharemeal.app.domain.admin

import com.sharemeal.app.core.common.AppResult

interface AdminAuthorizationVerifier {
    suspend fun verify(token: AdminAccessToken?): AppResult<AdminPrincipal>
}
