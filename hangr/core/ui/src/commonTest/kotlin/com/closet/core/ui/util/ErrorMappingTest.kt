package com.closet.core.ui.util

import com.closet.core.data.util.AppError
import com.closet.core.ui.resources.Res
import com.closet.core.ui.resources.error_database_constraint
import com.closet.core.ui.resources.error_database_not_found
import com.closet.core.ui.resources.error_unexpected
import com.closet.core.ui.resources.error_validation_invalid
import com.closet.core.ui.resources.error_validation_missing
import kotlin.test.Test
import kotlin.test.assertEquals
import shared.ui.text.uiText

class ErrorMappingTest {

    @Test
    fun notFoundHasNoArgs() {
        assertEquals(
            uiText(Res.string.error_database_not_found),
            AppError.DatabaseError.NotFound().asUserMessage(),
        )
    }

    @Test
    fun constraintViolationPassesMessageAsArg() {
        assertEquals(
            uiText(Res.string.error_database_constraint, "UNIQUE brand.name"),
            AppError.DatabaseError.ConstraintViolation("UNIQUE brand.name").asUserMessage(),
        )
    }

    @Test
    fun missingFieldPassesFieldNameAsArg() {
        assertEquals(
            uiText(Res.string.error_validation_missing, "name"),
            AppError.ValidationError.MissingField("name").asUserMessage(),
        )
    }

    @Test
    fun invalidInputPassesMessageAsArg() {
        assertEquals(
            uiText(Res.string.error_validation_invalid, "bad value"),
            AppError.ValidationError.InvalidInput("bad value").asUserMessage(),
        )
    }

    @Test
    fun unexpectedHasNoArgs() {
        assertEquals(
            uiText(Res.string.error_unexpected),
            AppError.Unexpected(null).asUserMessage(),
        )
    }
}
