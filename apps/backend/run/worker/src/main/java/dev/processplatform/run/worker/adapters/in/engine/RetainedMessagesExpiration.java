package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

/**
 * Uma rodada do vencimento das mensagens guardadas: um passo de atividade. O
 * que a rodada não alcançar fica para a seguinte, então ela não guarda estado.
 *
 * <p>
 * INVARIANT: nada aqui lê relógio nem faz I/O fora da atividade.
 */
public class RetainedMessagesExpiration implements MessageExpiryWorkflow {

  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
      .setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setMaximumAttempts(2).build())
      .build();

  private final MessageExpiryActivities activities = Workflow
      .newActivityStub(MessageExpiryActivities.class, ACTIVITY);

  @Override
  public MessageExpiryRound expire() {
    return activities.expireRetained();
  }
}
