package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.StartSamples;

/** O disparo dos Inícios por evento montado sobre os fakes. */
public final class StartRig {

  /** O relógio parado na ativação do vínculo. */
  public static final Clock CLOCK = Clock.fixed(StartSamples.ACTIVATED,
      ZoneOffset.UTC);
  public static final Duration ABANDONED_AFTER = Duration.ofDays(30);

  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final InMemoryStartableProcesses processes = new InMemoryStartableProcesses();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryStartOccurrences occurrences;
  private final FireStartOccurrence fire;
  private final EventStarts events;

  public StartRig(ExpressionEngine expressions) {
    this(expressions, CLOCK);
  }

  public StartRig(ExpressionEngine expressions, Clock clock) {
    this(expressions, clock, new InMemoryStartOccurrences());
  }

  public StartRig(ExpressionEngine expressions, Clock clock,
      InMemoryStartOccurrences occurrences) {
    this.occurrences = occurrences;
    this.fire = new FireStartOccurrence(occurrences, subscriptions, processes,
        runs, expressions, clock, ABANDONED_AFTER);
    this.events = new EventStarts(subscriptions, occurrences, fire, clock);
  }

  public InMemoryStartSubscriptions subscriptions() {
    return subscriptions;
  }

  public InMemoryStartableProcesses processes() {
    return processes;
  }

  public InMemoryRuns runs() {
    return runs;
  }

  public InMemoryStartOccurrences occurrences() {
    return occurrences;
  }

  public FireStartOccurrence fire() {
    return fire;
  }

  public EventStarts events() {
    return events;
  }

  public FireTimerStart timerStarts() {
    return new FireTimerStart(subscriptions, fire);
  }

  /** O id de cada ocorrência que pediu um cartão, na ordem. */
  public List<String> requested() {
    return occurrences.requested().stream()
        .map(request -> request.occurrence().id()).toList();
  }
}
