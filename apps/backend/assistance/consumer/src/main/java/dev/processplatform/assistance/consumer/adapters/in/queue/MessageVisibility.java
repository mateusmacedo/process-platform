package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.time.Duration;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.subscription.Cancellable;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * Mantém a mensagem escondida enquanto a sugestão é respondida.
 *
 * <p>
 * WHY: 60 s renovados a cada 20 s, para a mensagem de uma execução que morreu
 * voltar em um minuto, e não no prazo inteiro da função.
 */
@ApplicationScoped
public class MessageVisibility {

  private static final Logger LOG = Logger.getLogger(MessageVisibility.class);
  private static final int HIDDEN_SECONDS = 60;
  private static final Duration RENEWAL = Duration.ofSeconds(20);
  private static final Duration WAIT = Duration.ofSeconds(10);

  private final SqsAsyncClient sqs;
  private final String queueUrl;
  private final Duration renewalInterval;

  @Inject
  MessageVisibility(SqsAsyncClient sqs, @ConfigProperty(
      name = "assistance.suggestions-queue-url") String queueUrl) {
    this(sqs, queueUrl, RENEWAL);
  }

  /** NOTE: o teste encurta o intervalo da renovação. */
  MessageVisibility(SqsAsyncClient sqs, String queueUrl,
      Duration renewalInterval) {
    this.sqs = sqs;
    this.queueUrl = queueUrl;
    this.renewalInterval = renewalInterval;
  }

  /** Esconde agora e renova até o cancelamento do que é devolvido. */
  Cancellable keep(String receiptHandle) {
    hide(receiptHandle).await().atMost(WAIT);
    return Multi.createFrom().ticks().startingAfter(renewalInterval)
        .every(renewalInterval)
        .onOverflow().drop().onItem()
        .transformToUniAndConcatenate(tick -> hide(receiptHandle)
            .replaceWith(tick))
        .subscribe().with(tick -> {
        });
  }

  private Uni<Void> hide(String receiptHandle) {
    return Uni.createFrom()
        .completionStage(() -> sqs.changeMessageVisibility(
            request -> request.queueUrl(queueUrl).receiptHandle(receiptHandle)
                .visibilityTimeout(HIDDEN_SECONDS)))
        .replaceWithVoid().onFailure()
        .invoke(failure -> LOG.warnf("Message visibility not renewed cause=%s",
            failure.getClass().getSimpleName()))
        .onFailure().recoverWithNull();
  }
}
