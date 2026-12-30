package com.closet.features.recommendations.scoreboard

/**
 * The scoreboard baseline (spec §7) and the rule that guards it.
 *
 * [byPersona] holds each curated persona's committed [PersonaResult], keyed by [Persona.name].
 * No persona may get worse than its baseline: a check's fail rate may not rise, hit@10 may not
 * fall and the no-results rate may not rise. Rates are compared as exact fractions (by
 * cross-multiplication, tolerance 0), since the scoreboard is deterministic; a rate over 0
 * applicable, on either side, counts as unchanged. A check missing from either side, or a change in
 * the number of evaluated days (the simulation itself changed), is a regression too: re-record.
 * [improvements] lists what got better, so a PR can see when to re-record.
 */
object Baseline {
    /**
     * Re-recorded 2026-12-28 for #307 (outerwear for the occasion, raincoats for rain, summer skirts and warm tops out of
     * place): over all personas RAIN_READY fails went from 43 to 38 of 231 and WARM_ENOUGH from 153 to 151 of 894, for 1
     * fewer hit (251 of 345), 1 more NOT_TOO_WARM and 1 more THREE_DIFFER fail.
     *
     * Re-recorded 2026-12-27 for #307 (a coat on a cold day, more room for a layer under it; at home no outerwear or scarf):
     * over all personas WARM_ENOUGH fails went from 195 to 153 of 894, for 2 fewer hits (252 of 345) and 1 more
     * RAIN_READY fail. THREE_DIFFER fails went from 23 to 37 of 345: with few pieces for lounging, outfits at home
     * differed only by a jacket or scarf nobody would wear there.
     *
     * Re-recorded 2026-12-27 for #277 (shoes and accessories for the occasion, no open shoes in cool rain,
     * no shorts in the cold): over all personas FORMALITY fails went from 8 to 6 and RAIN_READY from 45 to 42, for
     * 4 more WARM_ENOUGH (of 894) and 3 more THREE_DIFFER (of 345) fails; hit@10 stayed the same in total.
     *
     * First recorded 2026-11-30 on engine commit dfda3816 (#147, the two-stage engine with the owner's calibration: warm
     * afternoons soften warmth, trench coats are rain-ready, the hit rule ignores a mid-layer over a base top): the five curated personas, a year each
     * from 2025-01-06, default taste weights (learned taste paused), neighbour backoff off (#149).
     * Re-record in the PR that intends to move a metric, with before and after numbers.
     */
    val byPersona: Map<String, PersonaResult> = mapOf(
        "office-commuter-menswear" to PersonaResult(
            persona = "office-commuter-menswear",
            evaluatedDays = 68,
            hitsAt10 = 47,
            noResultDays = 0,
            layeredCoreDays = 18,
            unreachableCoreDays = 0,
            savedShare = 0.32,
            checks = mapOf(
                CheckId.COMPLETE to CheckRate(0, 204),
                CheckId.WARM_ENOUGH to CheckRate(50, 168),
                CheckId.NOT_TOO_WARM to CheckRate(0, 72),
                CheckId.RAIN_READY to CheckRate(16, 36),
                CheckId.FORMALITY to CheckRate(0, 204),
                CheckId.CLEAN to CheckRate(0, 204),
                CheckId.NO_DOUBLED_SLOTS to CheckRate(0, 204),
                CheckId.THREE_DIFFER to CheckRate(7, 68),
                CheckId.NOT_ON_REPEAT to CheckRate(0, 132),
            ),
        ),
        "office-commuter-womenswear" to PersonaResult(
            persona = "office-commuter-womenswear",
            evaluatedDays = 71,
            hitsAt10 = 51,
            noResultDays = 0,
            layeredCoreDays = 17,
            unreachableCoreDays = 0,
            savedShare = 0.30434782608695654,
            checks = mapOf(
                CheckId.COMPLETE to CheckRate(0, 213),
                CheckId.WARM_ENOUGH to CheckRate(37, 174),
                CheckId.NOT_TOO_WARM to CheckRate(0, 72),
                CheckId.RAIN_READY to CheckRate(0, 33),
                CheckId.FORMALITY to CheckRate(0, 213),
                CheckId.CLEAN to CheckRate(0, 213),
                CheckId.NO_DOUBLED_SLOTS to CheckRate(0, 213),
                CheckId.THREE_DIFFER to CheckRate(10, 71),
                CheckId.NOT_ON_REPEAT to CheckRate(0, 153),
            ),
        ),
        "creature-of-habit-menswear" to PersonaResult(
            persona = "creature-of-habit-menswear",
            evaluatedDays = 64,
            hitsAt10 = 59,
            noResultDays = 0,
            layeredCoreDays = 25,
            unreachableCoreDays = 0,
            savedShare = 0.9090909090909091,
            checks = mapOf(
                CheckId.COMPLETE to CheckRate(0, 192),
                CheckId.WARM_ENOUGH to CheckRate(23, 192),
                CheckId.NOT_TOO_WARM to CheckRate(2, 21),
                CheckId.RAIN_READY to CheckRate(17, 78),
                CheckId.FORMALITY to CheckRate(6, 192),
                CheckId.CLEAN to CheckRate(0, 192),
                CheckId.NO_DOUBLED_SLOTS to CheckRate(0, 192),
                CheckId.THREE_DIFFER to CheckRate(7, 64),
                CheckId.NOT_ON_REPEAT to CheckRate(0, 126),
            ),
        ),
        "mix-and-matcher-womenswear" to PersonaResult(
            persona = "mix-and-matcher-womenswear",
            evaluatedDays = 73,
            hitsAt10 = 43,
            noResultDays = 0,
            layeredCoreDays = 2,
            unreachableCoreDays = 0,
            savedShare = 0.06896551724137931,
            checks = mapOf(
                CheckId.COMPLETE to CheckRate(0, 219),
                CheckId.WARM_ENOUGH to CheckRate(13, 219),
                CheckId.NOT_TOO_WARM to CheckRate(0, 156),
                CheckId.RAIN_READY to CheckRate(0, 3),
                CheckId.FORMALITY to CheckRate(0, 219),
                CheckId.CLEAN to CheckRate(0, 219),
                CheckId.NO_DOUBLED_SLOTS to CheckRate(0, 219),
                CheckId.THREE_DIFFER to CheckRate(0, 73),
                CheckId.NOT_ON_REPEAT to CheckRate(0, 159),
            ),
        ),
        "active-student" to PersonaResult(
            persona = "active-student",
            evaluatedDays = 69,
            hitsAt10 = 51,
            noResultDays = 0,
            layeredCoreDays = 13,
            unreachableCoreDays = 7,
            savedShare = 0.25,
            checks = mapOf(
                CheckId.COMPLETE to CheckRate(0, 207),
                CheckId.WARM_ENOUGH to CheckRate(28, 141),
                CheckId.NOT_TOO_WARM to CheckRate(0, 0),
                CheckId.RAIN_READY to CheckRate(5, 81),
                CheckId.FORMALITY to CheckRate(0, 207),
                CheckId.CLEAN to CheckRate(0, 207),
                CheckId.NO_DOUBLED_SLOTS to CheckRate(0, 207),
                CheckId.THREE_DIFFER to CheckRate(14, 69),
                CheckId.NOT_ON_REPEAT to CheckRate(0, 132),
            ),
        ),
    )

    /** One line per metric of [actual] worse than [baseline], naming persona, metric, baseline and actual. */
    fun regressions(actual: PersonaResult, baseline: PersonaResult): List<String> = buildList {
        if (actual.evaluatedDays != baseline.evaluatedDays) {
            add("${actual.persona}: baseline stale, evaluated days ${baseline.evaluatedDays} → ${actual.evaluatedDays}, re-record")
        }
        for (id in CheckId.entries) {
            if (id !in baseline.checks) add("${actual.persona}: ${id.name} missing from baseline")
            if (id !in actual.checks) add("${actual.persona}: ${id.name} missing from result")
        }
        moves(actual, baseline).filter { it.better == false }
            .forEach { add("${actual.persona}: ${it.metric} regressed from ${it.base} to ${it.now}") }
    }

    /** One line per metric of [actual] better than [baseline]; never a regression, only a hint to re-record. */
    fun improvements(actual: PersonaResult, baseline: PersonaResult): List<String> =
        moves(actual, baseline).filter { it.better == true }
            .map { "${actual.persona}: ${it.metric} improved from ${it.base} to ${it.now}" }

    /** A metric's baseline and actual counts and whether it got better (true), worse (false) or neither (null). */
    private class Move(val metric: String, val base: String, val now: String, val better: Boolean?)

    /** Every rate metric present on both sides, compared exactly; hit@10 is higher-is-better, the rest lower-is-better. */
    private fun moves(actual: PersonaResult, baseline: PersonaResult): List<Move> = buildList {
        fun move(metric: String, now: Int, nowOf: Int, base: Int, baseOf: Int, higherIsBetter: Boolean) {
            val sign = compare(now, nowOf, base, baseOf)
            val better = if (sign == null || sign == 0) null else (sign > 0) == higherIsBetter
            add(Move(metric, "$base/$baseOf", "$now/$nowOf", better))
        }
        move("hit@10", actual.hitsAt10, actual.evaluatedDays, baseline.hitsAt10, baseline.evaluatedDays, higherIsBetter = true)
        move("no results", actual.noResultDays, actual.evaluatedDays, baseline.noResultDays, baseline.evaluatedDays, higherIsBetter = false)
        for (id in CheckId.entries) {
            val now = actual.checks[id] ?: continue
            val base = baseline.checks[id] ?: continue
            move("${id.name} fail rate", now.fails, now.applicable, base.fails, base.applicable, higherIsBetter = false)
        }
    }

    /** Whether count/of and otherCount/otherOf differ as fractions; a rate over 0 differs from any rate over more. */
    internal fun rateDiffers(count: Int, of: Int, otherCount: Int, otherOf: Int): Boolean =
        if (of == 0 || otherOf == 0) of != otherOf else compare(count, of, otherCount, otherOf) != 0

    /** The sign of a/b − c/d, exactly; null when either denominator is 0 (no rate to compare). */
    private fun compare(a: Int, b: Int, c: Int, d: Int): Int? {
        if (b == 0 || d == 0) return null
        return (a.toLong() * d).compareTo(c.toLong() * b)
    }
}
