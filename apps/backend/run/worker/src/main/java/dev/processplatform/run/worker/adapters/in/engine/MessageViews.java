package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;

/**
 * As mensagens do processo na forma que o workflow projeta: a espera, quem
 * espera cada uma, o envio e o recebimento pela borda.
 */
final class MessageViews {

  private MessageViews() {
  }

  /**
   * O que o efeito mostra na projeção do passo. A espera que abre e fecha vai
   * no conjunto de quem espera ({@link #listenersOf}), e a carga que não bate
   * com a estrutura fica na linha de log e na resposta a quem entregou.
   */
  static List<EffectView> of(RunEffect.MessageEffect effect) {
    return switch (effect) {
      case RunEffect.MessageSent(String step, String name, String messageName, Map<String, Object> values, String retention) ->
        List.of(new MessageSent(step, EffectViews.nameOr(name, step),
            messageName, values, retention));
      case RunEffect.MessageCaught caught -> List.of(new MessageCaught(
          caught.step(), EffectViews.nameOr(caught.name(), caught.step()),
          caught.exception(),
          EffectViews.nameOr(caught.exceptionName(), caught.exception()),
          caught.messageName(), caught.interrupting()));
      case RunEffect.MessageMismatched mismatched -> List.of();
      case RunEffect.MessageWaitOpened opened -> List.of();
      case RunEffect.MessageWaitClosed closed -> List.of();
    };
  }

  /** A etapa que espera uma das mensagens, com o vencimento, se houver. */
  static EffectView waitStarted(RunOpenStep open, List<String> messageNames,
      Instant dueAt) {
    return new MessageWaitStarted(open.token(), open.step(),
        EffectViews.nameOr(open.name(), open.step()), messageNames,
        dueAt == null ? null : dueAt.toString());
  }

  /**
   * Quem espera cada mensagem, com o nome da etapa e o da borda e o que exige
   * das chaves de correlação, cada uma com o dono do valor em {@code keys}.
   */
  static List<MessageListenerView> listenersOf(RunLevel plan,
      List<RunMessageWait> waits, List<RunKeyValue> keys) {
    List<MessageListenerView> listeners = new ArrayList<>();
    for (RunMessageWait wait : waits) {
      RunStep step = plan.stepAt(wait.step()).orElseThrow();
      listeners.add(new MessageListenerView(wait.step(),
          EffectViews.nameOr(step.name(), wait.step()), wait.token(),
          wait.message(), exceptionOf(step, wait), wait.keys().stream()
              .map(criterion -> new AwaitedKey(criterion,
                  ownerOf(criterion, keys)))
              .toList()));
    }
    return listeners;
  }

  /** O dono do valor da chave, ou {@code null} quando ninguém a preencheu. */
  private static RunKeyOwner ownerOf(RunKeyCriterion criterion,
      List<RunKeyValue> keys) {
    return keys.stream()
        .filter(value -> value.key().equals(criterion.key().id()))
        .map(RunKeyValue::owner).findFirst().orElse(null);
  }

  /** A espera como a procura das mensagens guardadas a lê. */
  static RetainedWait retainedWaitOf(RunLevel plan, RunMessageWait wait) {
    ExceptionView boundary = exceptionOf(
        plan.stepAt(wait.step()).orElseThrow(), wait);
    return new RetainedWait(wait.token(), wait.message(), wait.keys(),
        plan.retentionOf(wait.message()).orElse(null),
        boundary != null && !boundary.interrupting());
  }

  private static ExceptionView exceptionOf(RunStep step,
      RunMessageWait wait) {
    return wait.exception() == null
        ? null
        : EffectViews.exceptionOf(step.boundary(wait.exception()));
  }
}
