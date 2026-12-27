package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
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
 * NOTE: {@code start} e {@code startAt} são idempotentes pelo id da execução: o
 * segundo início não cria outro workflow e não falha; {@code cause} é o
 * contexto do pedido de
 * início, cuja chave vira a causa das primeiras mensagens da execução.
 * {@code cancel}, {@code pause} e
 * {@code resume} entregam o pedido, com {@code cause}, o contexto de quem o
 * fez, para o motor dizer de qual operação é o que não mudou nada; o resultado
 * volta pelo workflow, como {@link EngineState}. {@code cancel} emite falso
 * quando o motor não conhece a execução, porque o início nunca chegou a ele.
 * {@code deliver} entrega a decisão com {@code delivery}
 * como identificador, que o motor deduplica, e emite a aceitação ou a recusa
 * com o motivo. {@code confirmMilestone} entrega a resposta do {@code board}
 * ao marco, com a chave de {@code cause} como identificador, que o motor usa
 * para descartar a mesma resposta entregue de novo. {@code signal} entrega o
 * sinal à espera por evento com o identificador do sinal, que o motor
 * deduplica, e {@code delivery}, a mensagem que o trouxe, como causa do que ele mudar, e
 * emite a entrega ou a recusa com o motivo. {@code resolve} entrega a
 * resolução de um incidente com {@code delivery} como identificador, que o
 * motor deduplica, e emite a aceitação ou a recusa com o motivo.
 * {@code expireCapacityWait} entrega o vencimento da espera por vaga de um
 * marco, com a chave de {@code cause} como identificador, que o motor usa para
 * descartar o mesmo vencimento entregue de novo. {@code describe} emite o
 * estado da execução no motor, para o
 * reconciliador.
 */
public interface ExecutionEngine {

  /** Começa a execução no único Início sem gatilho, que ninguém escolheu. */
  default Uni<Void> start(ProcessRun run, CommandContext cause) {
    return startAt(run, cause, StartPoint.unchosen());
  }

  /** Começa a execução no Início escolhido ou no do evento que ocorreu. */
  Uni<Void> startAt(ProcessRun run, CommandContext cause, StartPoint start);

  /**
   * Começa a execução da migração; com a entrada de retomada, ela começa na
   * etapa de destino, e não no Início.
   */
  Uni<Void> start(ProcessRun run, CommandContext cause,
      Optional<ResumeEntry> resume);

  Uni<Boolean> cancel(ProcessRun run, CommandContext cause);

  /**
   * Encerra a execução no motor sem compensação e sem fato: idempotente, sem
   * falha quando a execução já terminou ou nunca chegou ao motor.
   */
  Uni<Void> terminate(ProcessRun run, String reason, CommandContext cause);

  Uni<Void> pause(ProcessRun run, CommandContext cause);

  Uni<Void> resume(ProcessRun run, CommandContext cause);

  Uni<DecisionVerdict> deliver(ProcessRun run, Decision decision,
      IdempotencyKey delivery);

  Uni<Void> confirmMilestone(ProcessRun run, MilestoneResult result,
      CommandContext cause);

  Uni<SignalVerdict> signal(ProcessRun run, Signal signal,
      IdempotencyKey delivery);

  /**
   * Entrega o pedido sobre uma tarefa avulsa, com o identificador do pedido,
   * que o motor deduplica, e {@code delivery}, a mensagem que o trouxe, como
   * causa do que ele mudar; emite a entrega ou a recusa com o motivo.
   */
  Uni<AdHocVerdict> adHoc(ProcessRun run, AdHocCommand command,
      IdempotencyKey delivery);

  Uni<ResolutionVerdict> resolve(ProcessRun run, Resolution resolution,
      IdempotencyKey delivery);

  Uni<Void> expireCapacityWait(ProcessRun run, CapacityExpiry expiry,
      CommandContext cause);

  Uni<EngineState> describe(ProcessRun run);
}
