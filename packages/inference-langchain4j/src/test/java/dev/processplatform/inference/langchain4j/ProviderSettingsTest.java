package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import org.junit.jupiter.api.Test;

class ProviderSettingsTest {

  private static final TokenPrices PRICES = new TokenPrices(2_000_000,
      2_500_000, 100_000, 10_000_000);

  @Test
  void pointsOpenAiToItsConstantAddress() {
    assertEquals(URI.create("https://api.openai.com/v1"),
        ProviderSettings.openAi("gpt-6.2-sol", PRICES).endpoint());
  }

  @Test
  void pointsAnthropicToItsConstantAddress() {
    assertEquals(URI.create("https://api.anthropic.com/v1"),
        ProviderSettings.anthropic("claude-sonnet-5-6", PRICES).endpoint());
  }

  @Test
  void asksOpenAiForMediumEffort() {
    assertEquals("medium",
        ProviderSettings.openAi("gpt-6.2-sol", PRICES).reasoningEffort());
  }

  @Test
  void leavesTheAnthropicEffortToTheProvider() {
    assertEquals("", ProviderSettings.anthropic("claude-sonnet-5-6", PRICES)
        .reasoningEffort());
  }

  @Test
  void startsWithStrictTools() {
    assertTrue(
        ProviderSettings.openAi("gpt-6.2-sol", PRICES).strictTools());
  }

  @Test
  void turnsStrictToolsOff() {
    assertFalse(ProviderSettings.anthropic("claude-sonnet-5-6", PRICES)
        .withStrictTools(false)
        .strictTools());
  }

  @Test
  void refusesAModelWithoutName() {
    assertThrows(IllegalArgumentException.class,
        () -> ProviderSettings.openAi(" ", PRICES));
  }
}
