package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Uma operação da proposta, na forma plana do contrato: cada campo existe, e o
 * que o tipo não usa vem vazio.
 *
 * <p>
 * NOTE: {@code id} é temporário, vale só dentro da proposta e nomeia o bloco,
 * o ramo ou o campo que a operação cria. O editor cria o definitivo. O
 * {@code value} é texto; o tipo dele é o do dado citado em
 * {@code dataNodeId} e {@code dataKey}.
 */
public record ProposedOperation(OperationType type, String id, String nodeId,
    String port, String targetId, String edgeId, String branchId,
    String fieldId, String kind, String label, String source,
    String fieldType, String key, boolean required, List<String> options,
    String dataNodeId, String dataKey, String operator, String value,
    String assignee) {

  public ProposedOperation {
    Objects.requireNonNull(type, "type");
    options = List.copyOf(options);
  }

  /** A mesma operação, com outro valor. */
  ProposedOperation withValue(String newValue) {
    return new ProposedOperation(type, id, nodeId, port, targetId, edgeId,
        branchId, fieldId, kind, label, source, fieldType, key, required,
        options, dataNodeId, dataKey, operator, newValue, assignee);
  }

  /** A regra do campo que só muda se ele é obrigatório. */
  boolean hasComparison() {
    return !(dataKey.isEmpty() && operator.isEmpty() && value.isEmpty());
  }
}
