package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ProcessStart;
import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Um Início por evento que um vínculo inscreveu: o que o dispara, com o nome
 * da mensagem ou do sinal, ou o relógio dele.
 *
 * <p>
 * NOTE: {@code problem} diz por que o Início não dispara, como o tempo que não
 * pôde ser calculado; ele fica inscrito assim, para a tela mostrar o motivo.
 */
public record StartSubscription(String node, String name,
    EventDefinition.Type trigger, String definition,
    Optional<String> eventName, Optional<StartClock> clock,
    Optional<String> problem) {

  static final String WITHOUT_NAME = "O Início não diz o nome do evento.";
  private static final Set<EventDefinition.Type> TRIGGERS = Set.of(
      EventDefinition.Type.TIMER, EventDefinition.Type.SIGNAL,
      EventDefinition.Type.MESSAGE);

  public StartSubscription {
    Texts.require(node, "o nó do Início");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(trigger, "trigger");
    Texts.require(definition, "a definição do evento");
    Objects.requireNonNull(eventName, "eventName");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(problem, "problem");
  }

  /** As inscrições dos Inícios por evento, com o tempo contado de agora. */
  static List<StartSubscription> of(List<ProcessStart> starts,
      ExpressionEngine expressions, Instant activatedAt) {
    return starts.stream().filter(start -> !start.isPlain())
        .filter(start -> TRIGGERS.contains(start.trigger()))
        .map(start -> start.trigger() == EventDefinition.Type.TIMER
            ? timed(start, expressions, activatedAt)
            : named(start))
        .toList();
  }

  private static StartSubscription timed(ProcessStart start,
      ExpressionEngine expressions, Instant activatedAt) {
    StartSchedule.Reading read = StartSchedule.of(start.timer(), expressions);
    return new StartSubscription(start.node(), start.name(), start.trigger(),
        start.definition(), Optional.empty(),
        Optional.ofNullable(read.schedule())
            .map(schedule -> new StartClock(schedule, activatedAt)),
        Optional.ofNullable(read.problem()));
  }

  private static StartSubscription named(ProcessStart start) {
    Optional<String> eventName = Optional.ofNullable(start.eventName());
    return new StartSubscription(start.node(), start.name(), start.trigger(),
        start.definition(), eventName, Optional.empty(),
        eventName.isPresent() ? Optional.empty() : Optional.of(WITHOUT_NAME));
  }

  /** O próximo disparo do Início por tempo, com a contagem dada. */
  public Optional<Instant> nextAfter(int occurrences) {
    return clock.flatMap(current -> current.next(occurrences));
  }

  /** O Início espera o sinal ou a mensagem desse nome. */
  boolean listensTo(EventDefinition.Type type, String name) {
    return trigger == type && eventName.filter(name::equals).isPresent();
  }

  /**
   * O mesmo Início por tempo, com o mesmo agendamento, segue a contagem que
   * tinha na versão anterior do vínculo.
   */
  StartSubscription keepingCountOf(List<StartSubscription> earlier) {
    Optional<StartClock> before = earlier.stream()
        .filter(start -> start.node().equals(node)).findFirst()
        .flatMap(StartSubscription::clock);
    if (clock.isEmpty() || before.isEmpty()) {
      return this;
    }
    return new StartSubscription(node, name, trigger, definition, eventName,
        clock.map(current -> current.continuing(before.get())), problem);
  }
}
