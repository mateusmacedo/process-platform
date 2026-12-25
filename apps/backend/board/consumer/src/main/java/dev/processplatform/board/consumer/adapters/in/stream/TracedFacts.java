package dev.processplatform.board.consumer.adapters.in.stream;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.StreamBatch;
import dev.processplatform.outbox.StreamChanges;
import dev.processplatform.outbox.StreamRecord;
import dev.processplatform.outbox.TraceParent;
import io.smallrye.mutiny.Uni;

/**
 * Trata cada fato do stream dentro do span dele, com o nome do tipo, inclusive
 * o do tipo sem esquema no {@code contracts}, que fica só na outbox
 * ({@code process card.archived.v1}).
 *
 * <p>
 * WHY: o {@link StreamBatch} nomeia o span só com os tipos dos contratos. O
 * registro passa por ele sem tipo, e o span nasce aqui com a lista fechada do
 * {@link OutboxFacts}, como o {@code run-worker} faz com os comandos internos
 * dele (ADR 0055). A espera segura a thread da Lambda, que o lote já segurava,
 * para o span cobrir o fato inteiro.
 */
final class TracedFacts implements StreamChanges {

  static final Duration FACT_TIMEOUT = Duration.ofSeconds(20);
  private static final Messages NAMES = Messages
      .withSchemasAndCommands(OutboxFacts.READ);

  private final StreamChanges facts;

  TracedFacts(StreamChanges facts) {
    this.facts = Objects.requireNonNull(facts, "facts");
  }

  @Override
  public Uni<Void> apply(StreamRecord change) {
    Optional<String> type = facts.tracedType(change);
    if (type.isEmpty()) {
      return facts.apply(change);
    }
    return Uni.createFrom().voidItem()
        .invoke(() -> traced(type.get(), change));
  }

  private void traced(String type, StreamRecord change) {
    try (MessageSpan span = MessageSpan.process(type,
        change.text(TraceParent.FIELD), NAMES)) {
      awaited(change, span);
    }
  }

  private void awaited(StreamRecord change, MessageSpan span) {
    try {
      facts.apply(change).await().atMost(FACT_TIMEOUT);
    } catch (RuntimeException failure) {
      span.failed(failure);
      throw failure;
    }
  }
}
