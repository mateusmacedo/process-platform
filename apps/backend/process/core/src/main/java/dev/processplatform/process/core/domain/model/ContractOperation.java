package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * Uma operação do arquivo, para a pessoa escolher.
 *
 * <p>
 * NOTE: {@code sourceKey} é o que a identifica dentro do arquivo, igual em
 * toda leitura dele. {@code refusal} é o motivo de ela não poder ser
 * importada, e falta ({@code null}) na que pode.
 */
public record ContractOperation(String sourceKey, String name,
    String transport, String summary, String refusal) {

  public ContractOperation {
    Objects.requireNonNull(sourceKey, "sourceKey");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(transport, "transport");
    Objects.requireNonNull(summary, "summary");
  }

  public boolean isAccepted() {
    return refusal == null;
  }
}
