package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;

/** A mensagem endereçada a uma ativação e no que ela dá. */
class AddressedMessageTest {

  @Test
  void theKeyJoinsTheMessageAndTheActivation() {
    AddressedMessage message = new AddressedMessage("m-1", "evt-1", "token-1",
        "pagamento", Map.of());

    assertEquals("m-1#token-1", message.deliveryKey());
  }

  @Test
  void keepsTheNullValuesAndDoesNotFollowTheSource() {
    Map<String, Object> values = new HashMap<>();
    values.put("nota", null);

    AddressedMessage message = new AddressedMessage("m-1", "evt-1", "token-1",
        "pagamento", values);
    values.put("depois", 1);

    assertEquals(1, message.values().size());
    assertTrue(message.values().containsKey("nota"));
  }

  @Test
  void theMessageWithoutALoadHasNoValues() {
    assertEquals(Map.of(), new AddressedMessage("m-1", "evt-1", "token-1",
        "pagamento", null).values());
  }

  @ParameterizedTest
  @CsvSource({"' ',evt-1,token-1,pagamento", "m-1,' ',token-1,pagamento",
      "m-1,evt-1,' ',pagamento", "m-1,evt-1,token-1,' '"})
  void everyIdentifierIsRequired(String message, String delivery,
      String activation, String name) {
    Map<String, Object> none = Map.of();

    assertThrows(IllegalArgumentException.class,
        () -> new AddressedMessage(message, delivery, activation, name,
            none));
  }

  @Test
  void theResultComesFromWhatTheEngineDid() {
    assertEquals(MessageResult.DELIVERED,
        MessageResult.of(new Accepted(List.of())));
    assertEquals(MessageResult.MISMATCHED,
        MessageResult.of(new Accepted(List.of("valor"))));
    assertEquals(MessageResult.NOT_WAITING,
        MessageResult.of(new Rejected(Rejected.Reason.RUN_CLOSED)));
  }

  @Test
  void onlyTheDeliveredOnesWereReceived() {
    assertTrue(MessageResult.DELIVERED.received());
    assertTrue(MessageResult.MISMATCHED.received());
    assertFalse(MessageResult.AMBIGUOUS.received());
    assertFalse(MessageResult.NOT_WAITING.received());
    assertEquals("ambiguous", MessageResult.AMBIGUOUS.value());
  }

  @Test
  void aWaitNeedsAtLeastOneMessage() {
    ActivationId activation = new ActivationId("token-1");
    List<String> none = List.of();
    Optional<Instant> withoutDue = Optional.empty();

    assertThrows(IllegalArgumentException.class,
        () -> new MessageWaitStarted(activation, "n-wait", "Esperar", none,
            withoutDue));
  }
}
