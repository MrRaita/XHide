package dev.hfw.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IconHealthResolverTest {
    private fun probe(state: String, cause: String = "none", marker: Boolean = false) =
        IconProbeInfo(state = state, cause = cause, ts = 1L, boot = 5, enforcing = true, detail = "", markerPresent = marker, markerVersion = if (marker) 3 else 0)

    private fun resolve(p: IconProbeInfo?, supported: Boolean = true, online: Boolean = true, installedThisBoot: Boolean = false) =
        IconHealthResolver.resolve(supported, online, p, installedThisBoot)

    @Test fun unsupportedWinsOverEverything() {
        assertEquals(IconHealth.UNSUPPORTED, resolve(probe("ok"), supported = false))
    }

    @Test fun noResultOrOfflineIsUnknownNeverAnOldAnswer() {
        assertEquals(IconHealth.UNKNOWN, resolve(null))
        assertEquals(IconHealth.UNKNOWN, resolve(probe("unknown")))
        assertEquals(IconHealth.UNKNOWN, resolve(probe("ok"), online = false))
    }

    @Test fun okMeansWorking() {
        assertEquals(IconHealth.WORKING, resolve(probe("ok")))
    }

    @Test fun selinuxBlockWithoutModuleIsMissing() {
        assertEquals(IconHealth.MODULE_MISSING, resolve(probe("blocked", "selinux")))
    }

    @Test fun moduleInstalledThisBootNeedsReboot() {
        assertEquals(IconHealth.REBOOT_NEEDED, resolve(probe("blocked", "selinux"), installedThisBoot = true))
    }

    @Test fun moduleRanThisBootButStillBlockedIsIneffective() {
        assertEquals(IconHealth.INSTALLED_INEFFECTIVE, resolve(probe("blocked", "selinux", marker = true)))
        // a fresh install marker does not override the fact that the module already ran this boot
        assertEquals(IconHealth.INSTALLED_INEFFECTIVE, resolve(probe("blocked", "selinux", marker = true), installedThisBoot = true))
    }

    @Test fun nonSelinuxFailureIsOther() {
        assertEquals(IconHealth.FAILED_OTHER, resolve(probe("failed", "other")))
        assertEquals(IconHealth.FAILED_OTHER, resolve(probe("blocked", "other", marker = true)))
    }
}
