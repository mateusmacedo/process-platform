package dev.processplatform.run.core.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Um sinal difundido a uma execução que o escuta. O {@code deliveryId} é o
 * mesmo na repetição da entrega, e a execução o aplica uma vez.
 */
public record SignalBroadcast(String deliveryId, String signalName,
    Map<String, Object> values) {

  public SignalBroadcast {
    Objects.requireNonNull(deliveryId, "deliveryId");
    Objects.requireNonNull(signalName, "signalName");
    values = values == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
