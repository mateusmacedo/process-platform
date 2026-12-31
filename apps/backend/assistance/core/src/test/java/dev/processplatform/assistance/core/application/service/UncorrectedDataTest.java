package dev.processplatform.assistance.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.UnknownData;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolResult;

class UncorrectedDataTest {

  private static final UnknownData FREIGHT = new UnknownData("frete");
  private static final ToolResult UNKNOWN = ToolResult
      .refused("unknown_data");

  @Test
  void keepsTheLastDataRefused() {
    assertEquals(FREIGHT, UncorrectedData.after(null,
        List.of(citing("total", UNKNOWN), citing(" frete ", UNKNOWN))));
  }

  @Test
  void forgetsTheDataWhenALaterPartIsStored() {
    assertNull(UncorrectedData.after(FREIGHT,
        List.of(citing("valor", ToolResult.of(Map.of("seq", 1))))));
  }

  @Test
  void keepsTheDataThroughReadingsAndOtherRefusals() {
    assertEquals(FREIGHT, UncorrectedData.after(FREIGHT,
        List.of(citing("valor", ToolResult.of(Map.of("name", "Pedido"))),
            citing("valor", ToolResult.refused("out_of_selection")))));
  }

  @Test
  void namesNothingWhenTheCallCitesNoData() {
    assertNull(UncorrectedData.after(FREIGHT, List.of(citing(" ", UNKNOWN))));
    assertNull(UncorrectedData.after(FREIGHT, List.of(
        new ToolExchange(new ToolCall("c", "t", Map.of()), UNKNOWN))));
  }

  @Test
  void limitsTheTextOfTheModelAndHidesItFromTheLogs() {
    UnknownData cited = UncorrectedData.after(null,
        List.of(citing("x".repeat(500), UNKNOWN)));

    assertEquals(120, cited.key().length());
    assertFalse(cited.toString().contains("x"));
  }

  private static ToolExchange citing(String key, ToolResult result) {
    return new ToolExchange(
        new ToolCall("c", "set_branch_comparison", Map.of("dataKey", key)),
        result);
  }
}
