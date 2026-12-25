package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.MessageListener;
import dev.processplatform.run.core.domain.model.MessageSubscription;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;

/**
 * Os efeitos de mensagem na língua do {@code run-core}, a parte do
 * {@link EffectTranslation} que trata deles.
 */
final class MessageTranslation {

  private MessageTranslation() {
  }

  static InterpreterEffect effectOf(EffectView.MessageView view) {
    return switch (view) {
      case EffectView.MessageWaitStarted(var activation, var step, var stepName, var messageNames, var dueAt) ->
        new InterpreterEffect.MessageWaitStarted(new ActivationId(activation),
            step, stepName, messageNames,
            Optional.ofNullable(dueAt).map(Instant::parse));
      case EffectView.MessageListeners(var listeners) ->
        new InterpreterEffect.MessageListeners(listeners.stream()
            .map(MessageTranslation::listenerOf).toList());
      case EffectView.CorrelationKeys(var keys) ->
        new InterpreterEffect.CorrelationKeys(keys);
      case EffectView.MessageSent(var step, var stepName, var messageName, var values, var retention) ->
        new InterpreterEffect.MessageSent(step, stepName, messageName,
            values, Optional.ofNullable(retention));
      case EffectView.MessageCaught(var step, var stepName, var exception, var exceptionName, var messageName, var interrupting) ->
        new InterpreterEffect.MessageCaught(step, stepName, exception,
            exceptionName, messageName, interrupting);
      case EffectView.ActivityCancelled(var activation, var step, var stepName, var activityTitle, var messageName) ->
        new InterpreterEffect.ActivityCancelled(new ActivationId(activation),
            step, stepName, activityTitle, messageName);
    };
  }

  private static MessageListener listenerOf(MessageListenerView view) {
    return new MessageListener(
        new MessageSubscription(view.step(), view.activation(),
            view.message(), view.keys()),
        view.stepName(), Optional.ofNullable(view.exception())
            .map(MessageTranslation::exceptionOf));
  }

  private static TaskForm.ExceptionOption exceptionOf(ExceptionView view) {
    return new TaskForm.ExceptionOption(view.id(), view.name(),
        view.interrupting());
  }
}
