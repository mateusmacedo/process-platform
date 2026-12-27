package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartOccurrences;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Os Inícios inscritos no nome de um sinal ou de uma mensagem do workspace, e o
 * que cada ocorrência deles dá.
 */
public final class EventStarts {

  /**
   * O sinal ou a mensagem que ocorreu. {@code cause} é o identificador dela, o
   * mesmo em cada reentrega; {@code chain} é a cadeia de quem a causou, e
   * {@code byRun} diz que foi outra execução.
   */
  public record Event(WorkspaceId workspace, EventDefinition.Type type,
      String name, String cause, Map<String, Object> values, boolean byRun,
      CausalChain chain, String correlationId) {

    public Event {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(cause, "cause");
      Objects.requireNonNull(values, "values");
      Objects.requireNonNull(chain, "chain");
      Objects.requireNonNull(correlationId, "correlationId");
    }

    private CausalChain started() {
      return byRun ? chain.next() : chain;
    }
  }

  /** Quantos Inícios disparam ao mesmo tempo. */
  private static final int CONCURRENCY = 8;

  private final StartSubscriptions subscriptions;
  private final StartOccurrences occurrences;
  private final FireStartOccurrence fire;
  private final Clock clock;

  public EventStarts(StartSubscriptions subscriptions,
      StartOccurrences occurrences, FireStartOccurrence fire, Clock clock) {
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
    this.occurrences = Objects.requireNonNull(occurrences, "occurrences");
    this.fire = Objects.requireNonNull(fire, "fire");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** Dispara cada Início inscrito no nome do evento. */
  public Uni<List<StartFiring>> fireEach(Event event) {
    return listeningTo(event)
        .flatMap(starts -> Multi.createFrom().iterable(starts).onItem()
            .transformToUni(start -> fire(start, event)).merge(CONCURRENCY)
            .collect().asList());
  }

  /**
   * Dispara um só dos Inícios inscritos no nome, ou emite vazio sem nenhum. O
   * quadro reserva o nome de uma mensagem para um processo só; entre os Inícios
   * dele, vale o primeiro do desenho.
   */
  public Uni<Optional<StartFiring>> fireOne(Event event) {
    return listeningTo(event)
        .flatMap(starts -> starts.stream().findFirst()
            .map(start -> fire(start, event).map(Optional::of))
            .orElseGet(() -> Uni.createFrom().item(Optional.empty())));
  }

  /** O que uma entrega anterior do mesmo evento já iniciou. */
  public Uni<List<RecordedStart>> firedBefore(WorkspaceId workspace,
      String cause) {
    return occurrences.causedBy(workspace, cause);
  }

  private Uni<List<StartOccurrence>> listeningTo(Event event) {
    Instant now = clock.instant();
    return subscriptions.activeIn(event.workspace())
        .map(bindings -> bindings.stream()
            .flatMap(binding -> occurrencesIn(binding, event, now).stream())
            .toList());
  }

  private static List<StartOccurrence> occurrencesIn(StartBinding binding,
      Event event, Instant now) {
    return binding.listeningTo(event.type(), event.name()).stream()
        .map(start -> new StartOccurrence(binding, start, event.cause(), now,
            event.values(), event.started()))
        .toList();
  }

  private Uni<StartFiring> fire(StartOccurrence occurrence, Event event) {
    return fire.execute(new FireStartOccurrence.Command(occurrence,
        event.correlationId(), Optional.empty()));
  }
}
