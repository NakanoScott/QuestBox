package com.questbox.app.data

import com.questbox.app.domain.AppOpMode
import com.questbox.app.domain.ManagedAppOp
import org.junit.Assert.assertEquals
import org.junit.Test

class AppOpsParserTest {

    @Test
    fun `parses No operations as all DEFAULT`() {
        val result = AppOpsRepository.parseAppOpsOutput("No operations.\n")
        ManagedAppOp.entries.forEach { op ->
            assertEquals(AppOpMode.DEFAULT, result[op])
        }
    }

    @Test
    fun `parses standard Android 12-14 appops get output`() {
        val sample = """
            Uid mode: COARSE_LOCATION: ignore
            RUN_IN_BACKGROUND: ignore; time=+2m10s ago
            RUN_ANY_IN_BACKGROUND: ignore
            BOOT_COMPLETED: allow; rejectTime=+5m ago
            WAKE_LOCK: deny; duration=+12ms
            LEGACY_STORAGE: allow
        """.trimIndent()

        val parsed = AppOpsRepository.parseAppOpsOutput(sample)
        assertEquals(AppOpMode.IGNORE, parsed[ManagedAppOp.RUN_IN_BACKGROUND])
        assertEquals(AppOpMode.IGNORE, parsed[ManagedAppOp.RUN_ANY_IN_BACKGROUND])
        assertEquals(AppOpMode.ALLOW, parsed[ManagedAppOp.BOOT_COMPLETED])
        assertEquals(AppOpMode.DENY, parsed[ManagedAppOp.WAKE_LOCK])
    }

    @Test
    fun `unmentioned ops fall back to DEFAULT`() {
        val sample = "RUN_ANY_IN_BACKGROUND: ignore\n"
        val parsed = AppOpsRepository.parseAppOpsOutput(sample)

        assertEquals(AppOpMode.DEFAULT, parsed[ManagedAppOp.RUN_IN_BACKGROUND])
        assertEquals(AppOpMode.IGNORE, parsed[ManagedAppOp.RUN_ANY_IN_BACKGROUND])
        assertEquals(AppOpMode.DEFAULT, parsed[ManagedAppOp.BOOT_COMPLETED])
        assertEquals(AppOpMode.DEFAULT, parsed[ManagedAppOp.WAKE_LOCK])
    }
}
