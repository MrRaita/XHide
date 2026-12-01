package dev.hfw.data

/**
 * Turns what the hook reported into the state the UI shows. Pure, so it is unit-tested on the JVM.
 *
 * The boot-time probe is the only source of truth: ledger entries from earlier boots say nothing about whether a *new* overlay
 * can be created now, so they are not consulted. A real overlay attempt updates the probe result inside the hook.
 */
object IconHealthResolver {
    /**
     * @param installedThisBoot the module was installed during this boot (its install marker carries the current boot id),
     * so its rule is not loaded until the next reboot.
     */
    fun resolve(supported: Boolean, online: Boolean, probe: IconProbeInfo?, installedThisBoot: Boolean): IconHealth = when {
        !supported -> IconHealth.UNSUPPORTED
        !online || probe == null || probe.state == "unknown" -> IconHealth.UNKNOWN
        probe.state == "ok" -> IconHealth.WORKING
        probe.cause == "selinux" -> when {
            probe.markerPresent -> IconHealth.INSTALLED_INEFFECTIVE // the module ran this boot, yet the rule is not effective
            installedThisBoot -> IconHealth.REBOOT_NEEDED
            else -> IconHealth.MODULE_MISSING
        }
        else -> IconHealth.FAILED_OTHER
    }
}
