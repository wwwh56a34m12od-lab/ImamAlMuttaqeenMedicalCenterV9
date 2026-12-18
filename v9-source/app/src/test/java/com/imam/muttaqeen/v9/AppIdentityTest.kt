package com.imam.muttaqeen.v9

import org.junit.Assert.assertEquals
import org.junit.Test

/** Executable regression guard for the V9 application identity. */
class AppIdentityTest {
    @Test
    fun applicationIdAndVersionRemainV9() {
        assertEquals("com.imam.muttaqeen.v9", BuildConfig.APPLICATION_ID)
        assertEquals(9, BuildConfig.VERSION_CODE)
        assertEquals("9.0.0", BuildConfig.VERSION_NAME)
    }
}
