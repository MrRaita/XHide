package dev.hfw.core

import dev.hfw.state.Op
import dev.hfw.state.neutralState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StateStoreWipeTest {
    /** One test only: the store is a singleton and "wiped" is deliberately one-way within a process. */
    @Test fun removalPublishesNeutralStateThenDeletesEverythingButTheModuleMarkers() {
        val dir = Files.createTempDirectory("hfw-hook").toFile()
        try {
            StateStore.dir = dir.path
            File(dir, "icons").mkdirs()
            File(dir, "icons/a.png").writeBytes(byteArrayOf(1))
            File(dir, "icons/10_b.png").writeBytes(byteArrayOf(2))
            File(dir, "modcache.txt").writeText("x")
            File(dir, "sepolicy_ready").writeText("3:boot")
            File(dir, "sepolicy_installed").writeText("3:boot")
            StateStore.load()
            assertNotNull(StateStore.update(listOf(Op.Hide(0, "com.h", true), Op.Name("com.n", "N"))))
            assertTrue(File(dir, "state").isFile)

            val u = StateStore.neutralize()
            assertNotNull(u)
            assertEquals(neutralState().autoHide, StateStore.snapshot.autoHide)
            assertTrue(StateStore.snapshot.hide.isEmpty())
            assertFalse(StateStore.snapshot.shouldHide("any.module", 0, isModule = true)) // nothing is hidden any more

            val (deleted, left) = StateStore.wipeFiles()
            assertEquals(0, left)
            assertTrue(deleted >= 5) // state, state.bak, two icons, the icons dir, modcache
            assertEquals(setOf("sepolicy_ready", "sepolicy_installed"), dir.list()!!.toSet())

            // nothing may write into the directory again, and a reload must not bring the defaults back
            StateStore.update(listOf(Op.Name("com.n2", "N2")))
            StateStore.load()
            assertEquals(setOf("sepolicy_ready", "sepolicy_installed"), dir.list()!!.toSet())
            assertFalse(StateStore.snapshot.autoHide)
            assertTrue(StateStore.wiped)
        } finally {
            dir.deleteRecursively()
        }
    }
}
