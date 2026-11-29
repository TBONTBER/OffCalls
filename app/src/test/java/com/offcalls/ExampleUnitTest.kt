package com.offcalls

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Smoke test — proves the JVM unit-test source set compiles and runs
 * (`./gradlew testDebugUnitTest`). It deliberately references **no** production
 * code so it stays green before the units under test exist.
 *
 * The real suite is specced in `docs/unit-test-spec.md`; a delegate implements the
 * production logic (PhoneNormalizer / ContactMatcher) per the contract drafts there,
 * then fills in the test bodies alongside this file.
 */
class ExampleUnitTest {
    @Test
    fun harness_runs() {
        assertEquals(2, 1 + 1)
    }
}
