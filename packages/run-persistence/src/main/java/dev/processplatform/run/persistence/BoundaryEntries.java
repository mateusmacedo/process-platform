package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.ArmedBoundary;
import dev.processplatform.run.core.domain.model.BoundaryCycle;
import dev.processplatform.run.core.domain.model.BoundaryRef;

/** Os eventos de borda armados da execução em texto JSON. */
final class BoundaryEntries {

  /**
   * NOTE: {@code activation} falta na borda do bloco desenhado por dentro, que
   * não tem ativação própria, e {@code dueAt}, na que não é por tempo.
   * {@code cycle} só existe na que se repete.
   */
  record BoundaryEntry(String step,
      @JsonInclude(JsonInclude.Include.NON_NULL) String activation,
      String boundary, String name, String trigger, boolean interrupting,
      @JsonInclude(JsonInclude.Include.NON_NULL) String dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) CycleEntry cycle) {
  }

  /** O ciclo de uma borda, com a ocorrência que o relógio espera. */
  record CycleEntry(String timeCycle, int occurrence, String startedAt) {

    static CycleEntry of(BoundaryCycle cycle) {
      return new CycleEntry(cycle.timeCycle(), cycle.occurrence(),
          cycle.startedAt().toString());
    }

    BoundaryCycle cycle() {
      return new BoundaryCycle(timeCycle, occurrence,
          Instant.parse(startedAt));
    }
  }

  private BoundaryEntries() {
  }

  static String boundaries(List<ArmedBoundary> armed) {
    return JsonText
        .write(armed.stream().map(BoundaryEntries::entryOf).toList());
  }

  static List<ArmedBoundary> boundaries(String json) {
    return Stream.of(JsonText.read(json, BoundaryEntry[].class))
        .map(BoundaryEntries::armedOf).toList();
  }

  private static BoundaryEntry entryOf(ArmedBoundary armed) {
    BoundaryRef boundary = armed.boundary();
    return new BoundaryEntry(armed.step(),
        armed.activation().map(ActivationId::value).orElse(null),
        boundary.id(), boundary.name(), boundary.trigger(),
        armed.interrupting(),
        armed.dueAt().map(Instant::toString).orElse(null),
        armed.cycle().map(CycleEntry::of).orElse(null));
  }

  private static ArmedBoundary armedOf(BoundaryEntry entry) {
    return new ArmedBoundary(entry.step(),
        Optional.ofNullable(entry.activation()).map(ActivationId::new),
        new BoundaryRef(entry.boundary(), entry.name(), entry.trigger()),
        entry.interrupting(),
        Optional.ofNullable(entry.dueAt()).map(Instant::parse),
        Optional.ofNullable(entry.cycle()).map(CycleEntry::cycle));
  }
}
