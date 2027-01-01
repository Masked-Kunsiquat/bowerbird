package com.closet.core.ui.util

import com.closet.core.data.util.AppError
import com.closet.core.ui.resources.Res
import com.closet.core.ui.resources.error_database_constraint
import com.closet.core.ui.resources.error_database_not_found
import com.closet.core.ui.resources.error_database_query
import com.closet.core.ui.resources.error_unexpected
import com.closet.core.ui.resources.error_validation_invalid
import com.closet.core.ui.resources.error_validation_missing
import shared.ui.text.UiText
import shared.ui.text.uiText

fun AppError.asUserMessage(): UiText {
    return when (this) {
        is AppError.DatabaseError.NotFound ->
            uiText(Res.string.error_database_not_found)

        is AppError.DatabaseError.ConstraintViolation ->
            uiText(Res.string.error_database_constraint, message)

        is AppError.DatabaseError.QueryError ->
            uiText(Res.string.error_database_query)

        is AppError.ValidationError.InvalidInput ->
            uiText(Res.string.error_validation_invalid, message)

        is AppError.ValidationError.MissingField ->
            uiText(Res.string.error_validation_missing, fieldName)

        is AppError.Unexpected ->
            uiText(Res.string.error_unexpected)
    }
}
