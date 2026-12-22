package dev.processplatform.run.persistence;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.ProcessRun;

/** NOTE: {@code result} é a execução como o comando a gravou. */
public record Receipt(String requestHash, Outcome outcome, ProcessRun result) {

  public Receipt {
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(result, "result");
  }

  public boolean answers(String hash) {
    return requestHash.equals(hash);
  }
}
