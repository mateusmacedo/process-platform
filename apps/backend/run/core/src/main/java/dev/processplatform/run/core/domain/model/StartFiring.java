package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * No que deu uma ocorrência: o resultado e a execução pedida, o motivo da
 * recusa ou quem já tem a chave de correlação.
 */
public record StartFiring(StartOccurrence occurrence, StartResult result,
    Optional<RunId> run, Optional<StartRefusal> refusal,
    Optional<StartKeyHolder> holder) {

  public StartFiring {
    Objects.requireNonNull(occurrence, "occurrence");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(refusal, "refusal");
    Objects.requireNonNull(holder, "holder");
  }

  public static StartFiring fired(StartOccurrence occurrence) {
    return new StartFiring(occurrence, StartResult.FIRED,
        Optional.of(occurrence.run()), Optional.empty(), Optional.empty());
  }

  /** A ocorrência já gravada, com o instante e a execução da primeira vez. */
  public static StartFiring repeated(StartOccurrence occurrence,
      RecordedStart known) {
    return new StartFiring(occurrence.recordedAt(known.at()),
        StartResult.REPEATED, Optional.of(known.run()), Optional.empty(),
        Optional.empty());
  }

  public static StartFiring refused(StartOccurrence occurrence,
      StartRefusal refusal) {
    return new StartFiring(occurrence, StartResult.REFUSED, Optional.empty(),
        Optional.of(refusal), Optional.empty());
  }

  public static StartFiring held(StartOccurrence occurrence,
      StartKeyHolder holder) {
    return new StartFiring(occurrence, StartResult.HELD, Optional.empty(),
        Optional.empty(), Optional.of(holder));
  }

  /** O cartão foi pedido, por esta entrega ou por uma anterior. */
  public boolean started() {
    return result == StartResult.FIRED || result == StartResult.REPEATED;
  }
}
