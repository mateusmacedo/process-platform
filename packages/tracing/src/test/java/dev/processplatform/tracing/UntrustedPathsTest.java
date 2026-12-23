package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UntrustedPathsTest {

  private final UntrustedPaths paths = new UntrustedPaths(
      List.of("/v1/workspaces/*/inbound-integrations/*/events"));

  @ParameterizedTest
  @ValueSource(strings = {
      "/v1/workspaces/w-1/inbound-integrations/i-1/events",
      "/v1/workspaces/w-1/inbound-integrations/i-1/events/",
      "/v1/workspaces/w-1/inbound-integrations/i-1/events?x=1",
      "/v1/workspaces/w-1/inbound-integrations/i-1/events;x=1",
      "//v1/workspaces/w-1/inbound-integrations/i-1/events",
      "/v1/workspaces/w-1/inbound-integrations/i-1/%65vents",
      "/v1/workspaces/w-1/inbound-integrations/x/../i-1/events",
      "/v1/workspaces/w-1/inbound-integrations/i-1%2Fevents;x=1",
      "/v1/workspaces/w-1/inbound-integrations/i-1%2Fevents",
      "/v1/workspaces/;x/inbound-integrations/i-1/events",
      "/v1/workspaces/w-1/inbound-integrations/i-1/%",
      "http://host/v1/workspaces/w-1"})
  void coversTheOutsideRouteHoweverItIsWritten(String uri) {
    assertTrue(paths.covers(uri));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/workspaces/w-1/inbound-integrations",
      "/v1/workspaces/w-1/inbound-integrations/i-1/receptions",
      "/v1/workspaces/w-1/inbound-integrations/i-1/events/more"})
  void leavesTheOtherRoutesAlone(String uri) {
    assertFalse(paths.covers(uri));
  }

  @Test
  void coversTheRequestWithoutPath() {
    assertTrue(paths.covers(null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/any", "http://host/any"})
  void coversNothingWithoutAConfiguredRoute(String uri) {
    assertFalse(new UntrustedPaths(List.of()).covers(uri));
  }
}
