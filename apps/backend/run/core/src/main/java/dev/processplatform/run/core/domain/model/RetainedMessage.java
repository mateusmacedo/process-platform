package dev.processplatform.run.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.MessageRetention;

/**
 * A mensagem que chegou sem ninguém a esperar e fica guardada até
 * {@code expiresAt}, para a espera que abrir depois dela (ADR 0057).
 * {@code source} é a execução que a enviou, vazia na publicada de fora.
 */
public record RetainedMessage(WorkspaceId workspace, String messageName,
    String messageId, String deliveryId, Optional<RunId> source,
    Map<String, Object> values, Instant arrivedAt, Instant expiresAt) {

  public RetainedMessage {
    Objects.requireNonNull(workspace, "workspace");
    Texts.require(messageName, "o nome da mensagem");
    Texts.require(messageId, "o identificador da mensagem");
    Texts.require(deliveryId, "a entrega da mensagem");
    Objects.requireNonNull(source, "source");
    values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    Objects.requireNonNull(arrivedAt, "arrivedAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  /** A mesma mensagem endereçada à ativação que passou a esperá-la. */
  public AddressedMessage to(ActivationId activation) {
    return new AddressedMessage(messageId, deliveryId, activation.value(),
        messageName, values);
  }

  public boolean isSentBy(RunId run) {
    return source.equals(Optional.of(run));
  }

  /**
   * Se a mensagem ainda serve em {@code now} à espera cujo processo declara o
   * prazo {@code retention}, que falta ({@code null}) sem um.
   *
   * <p>
   * NOTE: a enviada por uma execução vence pelo prazo de quem a enviou. A
   * publicada de fora não tem declaração de quem envia: fica guardada pelo
   * teto, e quem diz até quando ela vale é a declaração de quem a recebe.
   */
  public boolean isInTimeFor(String retention, Instant now) {
    Optional<Instant> limit = source.isPresent()
        ? Optional.of(expiresAt)
        : MessageRetention.expiresAt(arrivedAt, retention);
    return limit.filter(now::isBefore).isPresent();
  }

  /** Por quanto tempo a mensagem ficou guardada até {@code now}. */
  public Duration heldUntil(Instant now) {
    return Duration.between(arrivedAt, now);
  }
}
