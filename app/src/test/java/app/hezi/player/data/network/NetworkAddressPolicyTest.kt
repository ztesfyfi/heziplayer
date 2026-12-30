package app.hezi.player.data.network

import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAddressPolicyTest {
    @Test
    fun publicOnlyRejectsPrivateAndSpecialIpv4Ranges() {
        listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "192.168.1.1",
            "169.254.1.1",
            "100.64.0.1",
            "192.0.2.1",
            "198.18.0.1",
            "203.0.113.1",
            "224.0.0.1"
        ).forEach { address ->
            assertFalse(address, NetworkAddressPolicy.isAllowed(ip(address), NetworkAccessPolicy.PUBLIC_ONLY))
        }
        assertTrue(NetworkAddressPolicy.isAllowed(ip("8.8.8.8"), NetworkAccessPolicy.PUBLIC_ONLY))
    }

    @Test
    fun userConfiguredAllowsPrivateLanButStillRejectsLoopbackAndReserved() {
        assertTrue(NetworkAddressPolicy.isAllowed(ip("192.168.1.10"), NetworkAccessPolicy.USER_CONFIGURED))
        assertTrue(NetworkAddressPolicy.isAllowed(ip("10.0.0.5"), NetworkAccessPolicy.USER_CONFIGURED))
        // Common Docker bridge and user-defined bridge ranges must remain reachable.
        assertTrue(NetworkAddressPolicy.isAllowed(ip("172.17.0.2"), NetworkAccessPolicy.USER_CONFIGURED))
        assertTrue(NetworkAddressPolicy.isAllowed(ip("172.30.4.8"), NetworkAccessPolicy.USER_CONFIGURED))
        assertTrue(NetworkAddressPolicy.isAllowed(ip("169.254.10.20"), NetworkAccessPolicy.USER_CONFIGURED))
        assertFalse(NetworkAddressPolicy.isAllowed(ip("127.0.0.1"), NetworkAccessPolicy.USER_CONFIGURED))
        assertFalse(NetworkAddressPolicy.isAllowed(ip("224.0.0.1"), NetworkAccessPolicy.USER_CONFIGURED))
        assertFalse(NetworkAddressPolicy.isAllowed(ip("100.64.0.1"), NetworkAccessPolicy.USER_CONFIGURED))
    }

    @Test
    fun publicOnlyRejectsIpv6UlaLinkLocalAndDocumentation() {
        listOf("::1", "fc00::1", "fe80::1", "2001:db8::1", "ff02::1").forEach { address ->
            assertFalse(address, NetworkAddressPolicy.isAllowed(ip(address), NetworkAccessPolicy.PUBLIC_ONLY))
        }
        assertTrue(NetworkAddressPolicy.isAllowed(ip("2606:4700:4700::1111"), NetworkAccessPolicy.PUBLIC_ONLY))
    }

    @Test
    fun userConfiguredAllowsIpv6UniqueLocalButNotLoopbackOrMulticast() {
        assertTrue(NetworkAddressPolicy.isAllowed(ip("fd12:3456::1"), NetworkAccessPolicy.USER_CONFIGURED))
        assertTrue(NetworkAddressPolicy.isAllowed(ip("fe80::1234"), NetworkAccessPolicy.USER_CONFIGURED))
        assertFalse(NetworkAddressPolicy.isAllowed(ip("::1"), NetworkAccessPolicy.USER_CONFIGURED))
        assertFalse(NetworkAddressPolicy.isAllowed(ip("ff02::1"), NetworkAccessPolicy.USER_CONFIGURED))
    }

    private fun ip(value: String): InetAddress = InetAddress.getByName(value)
}
