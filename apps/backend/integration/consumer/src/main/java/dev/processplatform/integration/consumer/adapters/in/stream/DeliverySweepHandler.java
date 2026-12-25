package dev.processplatform.integration.consumer.adapters.in.stream;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.Objects;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;

import dev.processplatform.integration.core.application.service.SweepDueDeliveries;
import dev.processplatform.outbox.MessageSpan;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code delivery-sweep}, disparada a cada minuto: republica as
 * entregas cuja próxima tentativa venceu. É a varredura das entregas, separada
 * da varredura da outbox.
 *
 * <p>
 * WHY: a entrega não tem outro gatilho além da fila; as retentativas e o
 * reenvio manual ficam gravados no índice e saem por esta função, com a reserva
 * do arrendamento que impede republicar a mesma entrega a cada minuto.
 *
 * <p>
 * NOTE: cada execução abre o span dela (ADR 0055), e a entrega que ela republica
 * fica ligada a ele.
 */
@Named(FunctionSpans.DELIVERY_SWEEP)
public class DeliverySweepHandler implements RequestStreamHandler {

  static final Duration SWEEP_TIMEOUT = Duration.ofSeconds(50);

  private static final Logger LOG = Logger
      .getLogger(DeliverySweepHandler.class);

  private final SweepDueDeliveries sweep;

  @Inject
  public DeliverySweepHandler(SweepDueDeliveries sweep) {
    this.sweep = Objects.requireNonNull(sweep, "sweep");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) {
    try (MessageSpan span = FunctionSpans.of(FunctionSpans.DELIVERY_SWEEP)) {
      swept(span);
    }
  }

  private void swept(MessageSpan span) {
    try {
      int republished = sweep.execute().await().atMost(SWEEP_TIMEOUT);
      LOG.infof("Delivery sweep republished=%d", republished);
    } catch (RuntimeException failure) {
      span.failed(failure);
      throw failure;
    }
  }
}
