package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/** A atividade que registra e apaga as mensagens guardadas que venceram. */
@ActivityInterface
public interface MessageExpiryActivities {

  MessageExpiryRound expireRetained();
}
