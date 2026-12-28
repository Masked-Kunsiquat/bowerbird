package com.closet.core.data.ai

import shared.nano.OnDeviceAiException.Reason

/** What hangr says for each [Reason]: the shared Nano code only gives the reason. Read by chat and photo captions. */
val Reason.userMessage: String
    get() = when (this) {
        Reason.NOT_AVAILABLE -> "On-device AI isn't available right now. Check Settings → AI."
        Reason.BUSY -> "On-device AI is busy. Try again in a moment."
        Reason.QUOTA_EXCEEDED -> "On-device AI has hit its daily usage limit. Try again later or switch providers in Settings."
        Reason.BACKGROUND_BLOCKED -> "On-device AI only works while Hangr is open on screen."
        Reason.REQUEST_TOO_LARGE -> "That request is too long for on-device AI. Try a shorter question."
        Reason.NEEDS_UPDATE -> "On-device AI needs a system update (AICore / Play services)."
        Reason.FAILED -> "On-device AI couldn't answer. Try again."
    }
