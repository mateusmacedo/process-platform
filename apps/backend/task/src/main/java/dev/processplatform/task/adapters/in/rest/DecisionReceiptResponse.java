package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.task.core.domain.model.HumanTask;

/**
 * O recibo da decisão: a tarefa, o estado em que ela ficou ({@code open} na
 * exceção não interruptiva, que deixa a etapa aberta), a decisão gravada e o
 * estado da entrega ao processo.
 *
 * <p>
 * NOTE: {@code delivery} é {@code pending}: a decisão foi gravada com o
 * {@code task.decided.v1} na mesma transação, e o processo a aplica depois.
 * A recusa do processo volta a tarefa à decisão (execução pausada) ou a
 * supera; o estado de agora fica em {@code GET .../tasks/{taskId}}. A
 * repetição com a mesma {@code Idempotency-Key} devolve o mesmo recibo.
 */
public record DecisionReceiptResponse(String taskId,
    @Schema(enumeration = {
        "decided", "open"}) String state,
    TaskResponse.Decision decision,
    @Schema(enumeration = {
        "pending"}) String delivery) {

  static final String PENDING = "pending";

  static DecisionReceiptResponse of(HumanTask task) {
    return new DecisionReceiptResponse(task.id().value(), task.state().value(),
        TaskResponse.Decision.of(task.decided().orElseThrow()), PENDING);
  }
}
