package com.telefam.company.app.data.remote

import com.telefam.company.app.data.repository.ActiveSession
import com.telefam.company.app.data.repository.TelefamAuthRepository
import com.telefam.company.app.data.repository.TelefamAuthResult
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Refreshes an expired access token once, then retries with the rotated token and server fingerprint. */
class TelefamAuthAuthenticator(
    private val repositoryProvider: () -> TelefamAuthRepository
) : Authenticator {
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val authorization = response.request.header("Authorization") ?: return null
        if (!authorization.startsWith("Bearer ")) return null
        val failedToken = authorization.removePrefix("Bearer ").trim()
        if (failedToken.isBlank()) return null

        synchronized(refreshLock) {
            val repository = repositoryProvider()
            val current = repository.restoreSession() ?: return null

            // Another request may already have rotated the shared session while this one waited.
            if (current.accessToken.isNotBlank() && current.accessToken != failedToken) {
                return retryWith(response, current)
            }

            val refreshed = runBlocking { repository.refreshSession() }
            val session = (refreshed as? TelefamAuthResult.Success)?.data ?: return null
            if (session.accessToken.isBlank() || session.accessToken == failedToken) return null
            return retryWith(response, session)
        }
    }

    private fun retryWith(response: Response, session: ActiveSession): Request =
        response.request.newBuilder()
            .header("Authorization", "Bearer ${session.accessToken}")
            .header("X-Telefam-Device-FP", session.deviceFingerprint)
            .build()

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
