package com.closet.core.data.util

import shared.base.result.DataResult

/** What [onSuccess] or [onError] makes of a [DataResult]. */
inline fun <T, R> DataResult<T>.fold(
    onSuccess: (T) -> R,
    onError: (Throwable) -> R,
): R = when (this) {
    is DataResult.Success -> onSuccess(data)
    is DataResult.Error -> onError(throwable)
}
