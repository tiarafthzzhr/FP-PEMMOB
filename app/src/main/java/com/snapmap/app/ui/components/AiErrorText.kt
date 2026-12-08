package com.snapmap.app.ui.components

import com.snapmap.app.R
import com.snapmap.app.ai.AiError

/** Pesan Bahasa Indonesia untuk setiap jenis kegagalan AI. */
fun AiError.messageRes(): Int = when (this) {
    AiError.NO_KEY -> R.string.ai_error_no_key
    AiError.DISABLED -> R.string.ai_error_disabled
    AiError.OFFLINE -> R.string.ai_error_offline
    AiError.INVALID_KEY -> R.string.ai_error_invalid_key
    AiError.RATE_LIMIT -> R.string.ai_error_rate_limit
    AiError.BAD_RESPONSE -> R.string.ai_error_bad_response
    AiError.TIMEOUT -> R.string.ai_error_timeout
    AiError.UNKNOWN -> R.string.ai_error_unknown
}
