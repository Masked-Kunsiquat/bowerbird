package com.lattice.core.data.testing

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Runs [block] in a test and waits for its answer, at most ten seconds: a value that never comes fails the test. */
fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }
