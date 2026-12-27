package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartSubscription;

/**
 * Um Início inscrito, em texto JSON. Os campos do relógio faltam no sinal, na
 * mensagem e no tempo que não pôde ser calculado.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record StartSubscriptionEntry(String node, String name, String trigger,
    String definition, String eventName, String timeDate, String timeCycle,
    String timeZone, String since, String problem) {

  static String write(List<StartSubscription> starts) {
    return JsonText
        .write(starts.stream().map(StartSubscriptionEntry::of).toList());
  }

  static List<StartSubscription> read(String json) {
    return Stream.of(JsonText.read(json, StartSubscriptionEntry[].class))
        .map(StartSubscriptionEntry::subscription).toList();
  }

  private static StartSubscriptionEntry of(StartSubscription start) {
    Optional<StartSchedule> schedule = start.clock().map(StartClock::schedule);
    return new StartSubscriptionEntry(start.node(), start.name(),
        start.trigger().value(), start.definition(),
        start.eventName().orElse(null),
        schedule.map(StartSchedule::timeDate).orElse(null),
        schedule.map(StartSchedule::timeCycle).orElse(null),
        schedule.map(StartSchedule::timeZone).orElse(null),
        start.clock().map(StartClock::since).map(Instant::toString)
            .orElse(null),
        start.problem().orElse(null));
  }

  private StartSubscription subscription() {
    return new StartSubscription(node, name,
        RunTable.stored(EventDefinition.Type.values(),
            EventDefinition.Type::value, trigger),
        definition, Optional.ofNullable(eventName),
        Optional.ofNullable(since).map(Instant::parse)
            .map(instant -> new StartClock(
                new StartSchedule(timeDate, timeCycle, timeZone), instant)),
        Optional.ofNullable(problem));
  }
}
