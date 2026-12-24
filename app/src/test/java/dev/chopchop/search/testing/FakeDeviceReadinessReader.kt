package dev.chopchop.search.testing

import dev.chopchop.search.onboarding.DeviceReadinessReader
import dev.chopchop.search.onboarding.PermissionStatus

/**
 * Shared fake [DeviceReadinessReader] for unit and UI tests.
 */
class FakeDeviceReadinessReader(
    override var manufacturer: String = "Nothing",
    var status: PermissionStatus = PermissionStatus(),
) : DeviceReadinessReader {
    override fun readPermissionStatus(): PermissionStatus = status
}
