package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.temporal.api.common.v1.Payload;
import io.temporal.common.converter.DataConverter;
import io.temporal.common.converter.GlobalDataConverter;

class ResolutionInputTest {

  private static final DataConverter CONVERTER = GlobalDataConverter.get();

  private static ResolutionInput confirmation(List<String> unchecked) {
    return new ResolutionInput("evt-1", "incident-1", "token-1",
        ResolutionInput.CONFIRM, null, Map.of("cnpj", "1"), null, null, null,
        unchecked);
  }

  private static Payload payloadOf(ResolutionInput input) {
    return CONVERTER.toPayload(input).orElseThrow();
  }

  private static ResolutionInput read(Payload payload) {
    return CONVERTER.fromPayload(payload, ResolutionInput.class,
        ResolutionInput.class);
  }

  @Test
  void keepsTheUncheckedFieldsThroughTheHistory() {
    ResolutionInput input = confirmation(List.of("cnpj", "socios/1/doc"));

    assertEquals(input, read(payloadOf(input)));
  }

  @Test
  void leavesTheEmptyFieldOutAndReadsItsAbsenceAsNothingUnchecked() {
    ResolutionInput input = confirmation(List.of());

    Payload payload = payloadOf(input);

    assertFalse(payload.getData().toStringUtf8().contains("uncheckedFields"),
        payload.getData().toStringUtf8());
    assertEquals(List.of(), read(payload).uncheckedFields());
    assertEquals(input, read(payload));
  }
}
