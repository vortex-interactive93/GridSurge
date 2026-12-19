package com.example.gridsurge.meta.engine

import com.example.gridsurge.meta.model.CallsignValidationState
import com.example.gridsurge.moderation.engine.ProfanityModerator
import com.example.gridsurge.moderation.model.ModerationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CallsignValidator {

    private const val MIN_LENGTH = 3
    private const val MAX_LENGTH = 16

    /**
     * Synchronous local sanity check using the 3-Tier Profanity & Impersonation Engine.
     */
    fun validateLocally(input: String): CallsignValidationState {
        val trimmed = input.trim()

        if (trimmed.length < MIN_LENGTH) {
            return CallsignValidationState.Invalid("CALLSIGN TOO SHORT (MIN $MIN_LENGTH)")
        }
        if (trimmed.length > MAX_LENGTH) {
            return CallsignValidationState.Invalid("CALLSIGN EXCEEDS $MAX_LENGTH CHARACTERS")
        }
        if (!Regex("^[a-zA-Z0-9._-]+$").matches(trimmed)) {
            return CallsignValidationState.Invalid("ONLY ALPHANUMERIC, '.', '_' OR '-' ALLOWED")
        }

        // Run the 3-Tier Profanity & Impersonation Engine
        return when (val modCheck = ProfanityModerator.instance.inspectCallsign(trimmed)) {
            is ModerationResult.Blocked -> CallsignValidationState.Invalid(modCheck.localizedReason)
            is ModerationResult.Allowed -> CallsignValidationState.ValidAvailable
        }
    }

    /**
     * Fast local validation (flexible callsigns with unique #GS-XXXX IDs).
     */
    suspend fun checkAvailabilityOnBackend(callsign: String): CallsignValidationState = withContext(Dispatchers.IO) {
        validateLocally(callsign)
    }
}
