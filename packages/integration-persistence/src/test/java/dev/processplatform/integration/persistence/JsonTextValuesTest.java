package dev.processplatform.integration.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class JsonTextValuesTest {

  @Test
  void nestsTheValuesUnderTheTexts() {
    assertEquals("{\"signalName\":\"parada\",\"values\":{\"a\":1}}",
        JsonText.object(Map.of("signalName", "parada"),
            Optional.of(Map.of("a", 1))));
    assertEquals("{\"signalName\":\"parada\",\"values\":{}}",
        JsonText.object(Map.of("signalName", "parada"),
            Optional.of(Map.of())));
  }
}
