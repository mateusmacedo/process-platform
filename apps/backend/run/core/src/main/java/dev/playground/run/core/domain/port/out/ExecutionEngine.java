package dev.playground.run.core.domain.port.out;

import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.Decision;
import dev.playground.run.core.domain.model.DecisionVerdict;
import dev.playground.run.core.domain.model.EngineState;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.MilestoneResult;
import dev.playground.run.core.domain.model.ProcessRun;
import io.smallrye.mutiny.Uni;

/**
 * O motor que executa o processo, na língua da execução (ADR 0029); o SDK do
 * Temporal fica só no adaptador do worker.
 *
 * <p>
 * NOTE: {@code start} é idempotente pelo id da execução: o segundo início não
 * cria outro workflow e não falha; {@code cause} é o contexto do pedido de
 * início, cuja chave vira a causa das primeiras mensagens da execução. {@code cancel}, {@code pause} e
 * {@code resume} entregam o pedido; o resultado volta pelo workflow, como
 * {@link EngineState}. {@code cancel} emite falso quando o motor não conhece a
 * execução, porque o início nunca chegou a ele. {@code deliver} entrega a decisão com {@code delivery}
 * como identificador, que o motor deduplica, e emite a aceitação ou a recusa
 * com o motivo. {@code confirmMilestone} entrega a resposta do {@code board}
 * ao marco, com {@code delivery} como identificador, que o motor usa para
 * descartar a mesma resposta entregue de novo. {@code describe} emite o estado da execução no motor, para o
 * reconciliador.
 */
public interface ExecutionEngine {

  Uni<Void> start(ProcessRun run, CommandContext cause);

  Uni<Boolean> cancel(ProcessRun run);

  Uni<Void> pause(ProcessRun run);

  Uni<Void> resume(ProcessRun run);

  Uni<DecisionVerdict> deliver(ProcessRun run, Decision decision,
      IdempotencyKey delivery);

  Uni<Void> confirmMilestone(ProcessRun run, MilestoneResult result,
      IdempotencyKey delivery);

  Uni<EngineState> describe(ProcessRun run);
}
