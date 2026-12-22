package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReservedRangesTest {

  @Test
  void blocksEachIpv4ReservedRange() throws UnknownHostException {
    List<String> addresses = List.of("10.0.0.1", "172.16.0.1", "192.168.1.1",
        "127.0.0.1", "0.0.0.1", "169.254.169.254", "192.0.0.1", "192.0.2.1",
        "198.51.100.1", "203.0.113.1", "192.88.99.1", "198.18.0.1", "224.0.0.1",
        "240.0.0.1", "255.255.255.255", "100.64.0.1");

    for (String address : addresses) {
      assertTrue(ReservedRanges.contains(InetAddress.getByName(address)),
          address);
    }
  }

  @Test
  void blocksEachIpv6ReservedRange() throws UnknownHostException {
    List<String> addresses = List.of("::", "::1", "::127.0.0.1", "::7f00:1",
        "::ffff:0:127.0.0.1", "100::1", "2001::1", "2001:2::1", "2001:db8::1",
        "2001:0:1::1", "fc00::1", "fe80::1", "ff02::1", "2002::1",
        "64:ff9b::1", "64:ff9b:1::1", "5f00::1", "2001:10::1", "2001:20::1",
        "3fff::1", "100:0:0:1::1", "1::1", "4000::1", "8000::1", "fec0::1",
        "::ff00:0:0");

    for (String address : addresses) {
      assertTrue(ReservedRanges.contains(InetAddress.getByName(address)),
          address);
    }
  }

  @Test
  void blocksIpv4MappedAddressesAsTheirIpv4() throws UnknownHostException {
    assertTrue(ReservedRanges.contains(InetAddress.getByName(
        "::ffff:127.0.0.1")));
    assertTrue(ReservedRanges.contains(InetAddress.getByName(
        "::ffff:169.254.169.254")));
    assertTrue(ReservedRanges.contains(InetAddress.getByName(
        "::ffff:192.0.2.1")));
  }

  @Test
  void blocksTheCloudWireserverAddressInEveryForm()
      throws UnknownHostException {
    assertTrue(ReservedRanges.contains(InetAddress.getByName("168.63.129.16")));
    assertTrue(ReservedRanges.contains(InetAddress.getByName(
        "::ffff:168.63.129.16")));
  }

  @Test
  void allowsPublicAddressesOnBothSidesOfEachBoundary()
      throws UnknownHostException {
    List<String> addresses = List.of("93.184.216.34", "1.1.1.1", "8.8.8.8",
        "172.32.0.1", "100.128.0.1", "2606:4700:4700::1111",
        "2001:4860:4860::8888", "::ffff:93.184.216.34");

    for (String address : addresses) {
      assertFalse(ReservedRanges.contains(InetAddress.getByName(address)),
          address);
    }
  }

  @Test
  void loadsEveryRangeOfTheClasspathResource() {
    InputStream source = ReservedRanges.class.getResourceAsStream(
        ReservedRanges.RESOURCE);

    assertEquals(39, ReservedRanges.loadRanges(source).size());
  }

  @Test
  void aMissingResourceFailsAtStartup() {
    assertThrows(IllegalStateException.class,
        () -> ReservedRanges.loadRanges(null));
  }

  @Test
  void aMalformedLineFailsNamingTheLine() {
    List<String> lines = List.of("# cabeçalho", "", "não é faixa");

    IllegalStateException error = assertThrows(IllegalStateException.class,
        () -> ReservedRanges.parse(lines));

    assertTrue(error.getMessage().contains("linha 3"), error.getMessage());
  }

  @Test
  void aPrefixBeyondTheAddressWidthFailsNamingTheLine()
      throws UnknownHostException {
    String zeroAddress = InetAddress.getByAddress(new byte[4]).getHostAddress();

    List<String> lines = List.of(zeroAddress + "/33");

    IllegalStateException error = assertThrows(IllegalStateException.class,
        () -> ReservedRanges.parse(lines));

    assertTrue(error.getMessage().contains("linha 1"), error.getMessage());
  }

  @Test
  void commentsAndBlankLinesAreIgnored() {
    assertEquals(0,
        ReservedRanges.parse(List.of("# só comentário", "   ")).size());
  }
}
