package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;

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
      case RunEffect.MessageSent sent -> List.of(new MessageSent(sent.step(),
          EffectViews.nameOr(sent.name(), sent.step()), sent.messageName(),
          sent.values()));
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

  /** Quem espera cada mensagem, com o nome da etapa e o da borda. */
  static List<MessageListenerView> listenersOf(RunLevel plan,
      List<RunMessageWait> waits) {
    List<MessageListenerView> listeners = new ArrayList<>();
    for (RunMessageWait wait : waits) {
      RunStep step = plan.stepAt(wait.step()).orElseThrow();
      listeners.add(new MessageListenerView(wait.step(),
          EffectViews.nameOr(step.name(), wait.step()), wait.token(),
          wait.message(), exceptionOf(step, wait)));
    }
    return listeners;
  }

  private static ExceptionView exceptionOf(RunStep step,
      RunMessageWait wait) {
    return wait.exception() == null
        ? null
        : EffectViews.exceptionOf(step.boundary(wait.exception()));
  }
}
