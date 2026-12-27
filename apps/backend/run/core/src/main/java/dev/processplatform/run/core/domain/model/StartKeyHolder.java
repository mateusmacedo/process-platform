package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/** Quem tem o valor da chave: a execução que o reservou e desde quando. */
public record StartKeyHolder(StartKey key, RunId run, Instant since) {

  public StartKeyHolder {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(since, "since");
  }
}
