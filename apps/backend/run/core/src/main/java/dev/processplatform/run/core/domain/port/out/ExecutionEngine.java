package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import io.smallrye.mutiny.Uni;

/**
 * O motor que executa o processo, na língua da execução (ADR 0029); o SDK do
 * Temporal fica só no adaptador do worker.
 *
 * <p>
 * NOTE: {@code start} é idempotente pelo id da execução: o segundo início não
 * cria outro workflow e não falha; {@code cause} é o contexto do pedido de
 * início, cuja chave vira a causa das primeiras mensagens da execução.
 * {@code cancel}, {@code pause} e
 * {@code resume} entregam o pedido; o resultado volta pelo workflow, como
 * {@link EngineState}. {@code cancel} emite falso quando o motor não conhece a
 * execução, porque o início nunca chegou a ele. {@code deliver} entrega a
 * decisão com {@code delivery}
 * como identificador, que o motor deduplica, e emite a aceitação ou a recusa
 * com o motivo. {@code confirmMilestone} entrega a resposta do {@code board}
 * ao marco, com {@code delivery} como identificador, que o motor usa para
 * descartar a mesma resposta entregue de novo. {@code signal} entrega o sinal
 * à espera por evento com o identificador do sinal, que o motor deduplica, e
 * {@code delivery}, a mensagem que o trouxe, como causa do que ele mudar, e
 * emite a entrega ou a recusa com o motivo. {@code resolve} entrega a
 * resolução de um incidente com {@code delivery} como identificador, que o
 * motor deduplica, e emite a aceitação ou a recusa com o motivo.
 * {@code expireCapacityWait} entrega o vencimento da espera por vaga de um
 * marco, com {@code delivery} como identificador, que o motor usa para
 * descartar o mesmo vencimento entregue de novo. {@code describe} emite o
 * estado da execução no motor, para o
 * reconciliador.
 */
public interface ExecutionEngine {

  /** Começa a execução no Início, sem entrada de retomada. */
  default Uni<Void> start(ProcessRun run, CommandContext cause) {
    return start(run, cause, Optional.empty());
  }

  /**
   * Começa a execução; com a entrada de retomada, ela começa na etapa de
   * destino da migração, e não no Início.
   */
  Uni<Void> start(ProcessRun run, CommandContext cause,
      Optional<ResumeEntry> resume);

  Uni<Boolean> cancel(ProcessRun run);

  /**
   * Encerra a execução no motor sem compensação e sem fato: idempotente, sem
   * falha quando a execução já terminou ou nunca chegou ao motor.
   */
  Uni<Void> terminate(ProcessRun run, String reason);

  Uni<Void> pause(ProcessRun run);

  Uni<Void> resume(ProcessRun run);

  Uni<DecisionVerdict> deliver(ProcessRun run, Decision decision,
      IdempotencyKey delivery);

  Uni<Void> confirmMilestone(ProcessRun run, MilestoneResult result,
      IdempotencyKey delivery);

  Uni<SignalVerdict> signal(ProcessRun run, Signal signal,
      IdempotencyKey delivery);

  Uni<ResolutionVerdict> resolve(ProcessRun run, Resolution resolution,
      IdempotencyKey delivery);

  Uni<Void> expireCapacityWait(ProcessRun run, CapacityExpiry expiry,
      IdempotencyKey delivery);

  Uni<EngineState> describe(ProcessRun run);
}
