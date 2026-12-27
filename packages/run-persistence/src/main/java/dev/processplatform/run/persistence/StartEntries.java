package dev.processplatform.run.persistence;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.run.core.domain.model.StartTaken;

/** O Início por onde a execução começou, em texto JSON. */
final class StartEntries {

  /** NOTE: {@code trigger} e {@code eventName} faltam no Início simples. */
  record StartEntry(String step, String name,
      @JsonInclude(JsonInclude.Include.NON_NULL) String trigger,
      @JsonInclude(JsonInclude.Include.NON_NULL) String eventName) {
  }

  private StartEntries() {
  }

  static String start(StartTaken taken) {
    return JsonText.write(new StartEntry(taken.step(), taken.stepName(),
        taken.trigger().orElse(null), taken.eventName().orElse(null)));
  }

  static StartTaken start(String json) {
    StartEntry entry = JsonText.read(json, StartEntry.class);
    return new StartTaken(entry.step(), entry.name(),
        Optional.ofNullable(entry.trigger()),
        Optional.ofNullable(entry.eventName()));
  }
}
