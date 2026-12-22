package dev.processplatform.task.persistence;

import java.util.Objects;

import dev.processplatform.task.core.domain.model.HumanTask;

/** NOTE: {@code result} é a tarefa como o comando a gravou. */
public record Receipt(String requestHash, Outcome outcome, HumanTask result) {

  public Receipt {
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(result, "result");
  }

  public boolean answers(String hash) {
    return requestHash.equals(hash);
  }
}
