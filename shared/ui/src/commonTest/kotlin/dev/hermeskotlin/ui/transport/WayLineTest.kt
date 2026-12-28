package dev.hermeskotlin.ui.transport

import dev.hermeskotlin.core.transport.TransportChoice
import dev.hermeskotlin.core.transport.TransportKind
import dev.hermeskotlin.core.transport.TransportRelay
import dev.hermeskotlin.core.transport.TransportSsh
import kotlin.test.Test
import kotlin.test.assertEquals

/** The way drawn to a gateway is the one its connections take, not the one that is only picked. */
class WayLineTest {

    private val ssh = TransportSsh(host = "ssh.fixture.example", user = "hermes", hostKey = "ssh-ed25519 AAAA")
    private val relay = TransportRelay(relay = "wss://relay.fixture.example", room = "abcd", hostKey = "AAAA")

    @Test
    fun aWayIsTakenOnceItIsSetUp() {
        assertEquals(Way.Straight, wayTo(GATEWAY, TransportChoice()))
        assertEquals(Way.Ssh, wayTo(GATEWAY, TransportChoice(TransportKind.Ssh, ssh = ssh)))
        assertEquals(Way.Relay, wayTo(GATEWAY, TransportChoice(TransportKind.Relay, relay = relay)))
        // No trusted key yet, a pairing code not spent yet, or set up but not the one picked: still straight there.
        assertEquals(Way.Straight, wayTo(GATEWAY, TransportChoice(TransportKind.Ssh, ssh = ssh.copy(hostKey = null))))
        assertEquals(Way.Straight, wayTo(GATEWAY, TransportChoice(TransportKind.Relay, relay = relay.copy(token = "once"))))
        assertEquals(Way.Straight, wayTo(GATEWAY, TransportChoice(TransportKind.Direct, ssh = ssh, relay = relay)))
    }

    @Test
    fun aTailnetAddressIsReachedThroughTheTailnet() {
        assertEquals(Way.Tailnet, wayTo("https://box.tail0000.ts.net", TransportChoice()))
        assertEquals(Way.Tailnet, wayTo("http://100.101.102.103:9119", TransportChoice()))
        assertEquals(Way.Straight, wayTo("http://192.0.2.7:9119", TransportChoice()))
        // Through a tunnel it is the tunnel that shows, wherever the gateway is.
        assertEquals(Way.Ssh, wayTo("https://box.tail0000.ts.net", TransportChoice(TransportKind.Ssh, ssh = ssh)))
    }

    private companion object {
        const val GATEWAY = "https://gw.fixture.example:9119"
    }
}
