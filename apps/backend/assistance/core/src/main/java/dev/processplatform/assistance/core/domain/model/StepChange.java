package dev.processplatform.assistance.core.domain.model;

import java.util.Map;
import java.util.Objects;

/**
 * Um bloco que já existia e a proposta muda por dentro.
 *
 * <p>
 * NOTE: {@code before} e {@code after} têm a forma do bloco na entrada do
 * modelo, com o responsável, os candidatos e a regra de cada campo. No
 * {@code after}, o ramo ou o campo que ganha uma regra traz {@code comparison}
 * no lugar da expressão, e o bloco que ganha responsável traz
 * {@code assigneeText} no lugar de {@code assignee} e de {@code candidates}.
 */
public record StepChange(String nodeId, Map<String, Object> before,
    Map<String, Object> after) {

  public StepChange {
    Objects.requireNonNull(nodeId, "nodeId");
    Objects.requireNonNull(before, "before");
    Objects.requireNonNull(after, "after");
  }
}
