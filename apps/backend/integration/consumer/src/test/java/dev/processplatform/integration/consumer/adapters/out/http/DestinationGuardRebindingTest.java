package dev.processplatform.integration.consumer.adapters.out.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.WebhookUrl;
import io.smallrye.mutiny.Uni;

/**
 * WHY: a conferência resolve o nome uma vez e fixa o endereço do veredito. Um
 * resolvedor que muda a resposta depois não entra na conexão, porque o envio
 * usa o endereço do veredito e nunca consulta o nome de novo.
 */
class DestinationGuardRebindingTest {

  private static final String PUBLIC_ADDRESS = "93.184.216.34";
  private static final String PRIVATE_ADDRESS = "10.0.0.5";

  @Test
  void thePinnedVerdictKeepsTheAddressValidatedOnTheFirstAnswer() {
    AtomicInteger lookups = new AtomicInteger();
    DestinationGuard guard = new DestinationGuard(host -> {
      boolean first = lookups.incrementAndGet() == 1;
      return Uni.createFrom()
          .item(List.of(first ? PUBLIC_ADDRESS : PRIVATE_ADDRESS));
    }, false, Set.of());

    DestinationGuard.Verdict verdict = guard.check(
        new WebhookUrl("https://rebind.example.com/in")).await().indefinitely();

    assertEquals(new DestinationGuard.Pinned("rebind.example.com", 443, true,
        PUBLIC_ADDRESS), verdict);
    assertEquals(1, lookups.get());
  }

  @Test
  void aNameThatAnswersAnyPrivateAddressIsRefusedWithoutAConnection() {
    DestinationGuard guard = new DestinationGuard(host -> Uni.createFrom()
        .item(List.of(PUBLIC_ADDRESS, PRIVATE_ADDRESS)), false, Set.of());

    DestinationGuard.Verdict verdict = guard.check(
        new WebhookUrl("https://mixed.example.com/in")).await().indefinitely();

    assertInstanceOf(DestinationGuard.Refused.class, verdict);
  }
}
