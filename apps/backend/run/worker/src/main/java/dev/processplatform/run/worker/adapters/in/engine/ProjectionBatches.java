package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.temporal.workflow.Workflow;

/**
 * O corte da projeção de um passo em lotes: o passo que abre, fecha ou cancela
 * muitas etapas de uma vez (o "para cada" aberto para até 100 itens, ADR 0041)
 * vira várias gravações, na ordem dos efeitos, cada uma com a própria causa e
 * todas com o estado das etapas depois do passo.
 *
 * <p>
 * WHY: a transação do DynamoDB aceita 100 ações e 4 MB, e o motor, 2 MB na
 * entrada de uma atividade. Cada efeito vira no máximo um fato, e cada fato
 * grava até três itens (o evento, a linha do tempo e o incidente), além da
 * execução, do recibo e da cópia da filha na partição da mãe: 30 fatos chegam
 * a 93 ações.
 *
 * <p>
 * INVARIANT: o corte entra no que o workflow repete no replay. Mudar um limite
 * ou o JSON de um efeito muda o número de atividades de um passo já gravado, e
 * pede uma versão nova do marcador ({@link #MARKER}).
 */
final class ProjectionBatches {

  static final String MARKER = "bpmn-projection-batches";
  static final int MAX_FACTS = 30;

  /**
   * NOTE: conta o corpo inteiro da projeção. A vírgula entre os efeitos e o
   * número do lote na causa ficam fora da conta: cabem na folga até os
   * 2.097.152 bytes que o motor aceita.
   */
  static final int MAX_BODY_BYTES = 2_000_000;

  private static final int WITH_BATCHES = 1;
  private static final String BATCH_SEPARATOR = "/";
  private static final ObjectMapper JSON = new ObjectMapper();

  private ProjectionBatches() {
  }

  /** Se esta execução corta o passo; a de um histórico anterior, não. */
  static boolean onInThisRun() {
    return Workflow.getVersion(MARKER, Workflow.DEFAULT_VERSION,
        WITH_BATCHES) >= WITH_BATCHES;
  }

  /**
   * Os lotes do passo, ou só ele, quando cabe num lote ou quando a execução
   * não corta; {@code on} só é consultado pelo passo que não cabe.
   */
  static List<Projection> of(Projection step, BooleanSupplier on) {
    if (step.effects().size() < 2) {
      return List.of(step);
    }
    List<List<EffectView>> cut = cut(step);
    return cut.size() > 1 && on.getAsBoolean()
        ? numbered(step, cut)
        : List.of(step);
  }

  /** O efeito que sozinho passa do corpo fica num lote só dele. */
  private static List<List<EffectView>> cut(Projection step) {
    int room = MAX_BODY_BYTES
        - bytesOf(batchOf(step, List.of(), step.cause()));
    List<List<EffectView>> batches = new ArrayList<>();
    List<EffectView> batch = new ArrayList<>();
    int used = 0;
    for (EffectView effect : step.effects()) {
      int bytes = bytesOf(effect);
      boolean full = batch.size() == MAX_FACTS || used + bytes > room;
      if (full && !batch.isEmpty()) {
        batches.add(batch);
        batch = new ArrayList<>();
        used = 0;
      }
      batch.add(effect);
      used += bytes;
    }
    batches.add(batch);
    return batches;
  }

  private static List<Projection> numbered(Projection step,
      List<List<EffectView>> cut) {
    List<Projection> batches = new ArrayList<>();
    for (List<EffectView> effects : cut) {
      batches.add(batchOf(step, effects,
          causeOf(step.cause(), batches.size() + 1)));
    }
    return batches;
  }

  /**
   * A causa do lote, a mesma sempre que o passo se repete.
   *
   * <p>
   * WHY: a causa é a chave do recibo que impede gravar o lote duas vezes. O
   * primeiro fica com a do passo, por onde a linha do tempo reconhece a
   * entrega repetida de uma mensagem; o sufixo dos demais é curto porque a
   * chave tem no máximo 128 caracteres e a causa de uma filha já leva o id de
   * cada mãe.
   */
  private static String causeOf(String cause, int number) {
    return number == 1 ? cause : cause + BATCH_SEPARATOR + number;
  }

  private static Projection batchOf(Projection step, List<EffectView> effects,
      String cause) {
    return new Projection(step.workspaceId(), step.runId(), effects, cause,
        step.correlationId(), step.steps());
  }

  private static int bytesOf(Object value) {
    try {
      return JSON.writeValueAsBytes(value).length;
    } catch (JsonProcessingException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
