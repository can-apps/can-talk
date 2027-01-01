/* Copyright 2026 CAN Talk contributors. SPDX-License-Identifier: Apache-2.0 */
package com.google.android.accessibility.talkback.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NvdaRemoteLinkTest {
  @Test fun readsServerPortKeyAndMode() {
    val link = NvdaRemoteLink.parse("nvdaremote://example.com:7000?key=abc123&mode=leader")!!
    assertEquals(NvdaRemoteEndpoint("example.com", 7000), link.endpoint)
    assertEquals("abc123", link.key)
    assertTrue(link.controlsComputer)
  }

  @Test fun oldModeNamesDefaultPortAndIpv6() {
    assertTrue(NvdaRemoteLink.parse("NVDAREMOTE://example.com/?key=a&mode=Master")!!.controlsComputer)
    assertFalse(NvdaRemoteLink.parse("nvdaremote://example.com?key=a&mode=slave")!!.controlsComputer)
    assertFalse(NvdaRemoteLink.parse("nvdaremote://example.com?key=a&mode=follower")!!.controlsComputer)
    assertEquals(6837, NvdaRemoteLink.parse("nvdaremote://example.com?key=a&mode=master")!!.endpoint.port)
    assertEquals("::1", NvdaRemoteLink.parse("nvdaremote://[::1]:6837?key=a&mode=master")!!.endpoint.host)
  }

  @Test fun keyIsDecodedAndKeptExactly() {
    assertEquals(" mi clave+ñ&1 ",
      NvdaRemoteLink.parse("nvdaremote://h.com?key=+mi%20clave%2B%C3%B1%261+&mode=leader")!!.key)
  }

  @Test fun findsTheLinkInsideAMessage() {
    val link = NvdaRemoteLink.find("Hola, conéctate (nvdaremote://h.com:6837?key=9&mode=leader). ¡Gracias!")!!
    assertEquals("h.com", link.endpoint.host)
    assertTrue(link.controlsComputer)
    assertNull(NvdaRemoteLink.find("https://h.com?key=9&mode=leader"))
    assertNull(NvdaRemoteLink.find(null))
  }

  @Test fun refusesMalformedLinks() {
    for (link in listOf(
      "nvdaremote://h.com", "nvdaremote://?key=a&mode=leader", "nvdaremote://h.com?mode=leader",
      "nvdaremote://h.com?key=&mode=leader", "nvdaremote://h.com?key=a", "nvdaremote://h.com?key=a&mode=x",
      "nvdaremote://h.com:0?key=a&mode=leader", "nvdaremote://h.com:99999?key=a&mode=leader",
      "nvdaremote://user@h.com?key=a&mode=leader", "nvdaremote://h.com/x?key=a&mode=leader",
      "nvdaremote://h.com?key=a&key=b&mode=leader", "nvdaremote://h.com?key=%zz&mode=leader",
      "nvdaremote://h.com?key=%FF&mode=leader", "nvdaremote://h.com?key=a&mode=leader#x",
    )) assertNull(link, NvdaRemoteLink.parse(link))
  }

  @Test fun theKeyIsNotInItsDescription() {
    assertFalse(NvdaRemoteLink.parse("nvdaremote://h.com?key=secret&mode=leader").toString().contains("secret"))
  }
}
