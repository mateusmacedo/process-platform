package dev.processplatform.integration.consumer.floci;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;

/**
 * O segredo de assinatura não sai do Secrets Manager: não aparece nos logs, nas
 * respostas dos handlers, nos itens gravados nem nos pedidos ao receptor, nas
 * entregas com falha e nas que chegaram.
 */
@Tag("floci")
class FlociSecrecyFlowTest extends FlociDeliveryScenario {

  private final List<String> logged = new CopyOnWriteArrayList<>();
  private final Handler capture = new Handler() {
    private final SimpleFormatter formatter = new SimpleFormatter();

    @Override
    public void publish(LogRecord entry) {
      logged.add(formatter.formatMessage(entry) + " "
          + Arrays.toString(entry.getParameters()) + " "
          + entry.getThrown());
    }

    @Override
    public void flush() {
      throw new UnsupportedOperationException("a captura grava na hora");
    }

    @Override
    public void close() {
      logged.clear();
    }
  };
  private FlociReceiver receiver;
  private Level previousLevel;

  @BeforeEach
  void startReceiverAndCaptureLogs() throws IOException {
    receiver = new FlociReceiver();
    Logger root = Logger.getLogger("");
    previousLevel = root.getLevel();
    root.setLevel(Level.ALL);
    capture.setLevel(Level.ALL);
    root.addHandler(capture);
  }

  @AfterEach
  void stopReceiverAndReleaseLogs() {
    Logger root = Logger.getLogger("");
    root.removeHandler(capture);
    root.setLevel(previousLevel);
    receiver.close();
  }

  @Test
  void theSigningSecretStaysOutOfLogsResponsesItemsAndRequests()
      throws Exception {
    CreateWebhook.Created created = subscribe(receiver.url("/hook"));
    String secret = created.secret().reveal();
    String key = secret.substring("whsec_".length());

    receiver.respondWith(500);
    DeliveryAttempt attempt = deliverOnce(allowing(receiver));
    receiver.respondWith(200);
    clock.moveTo(stateOf(attempt).nextAttemptAt().plusSeconds(1));
    String sweepResponse = sweep();
    String deliveryResponse = invoke(deliveriesHandler(allowing(receiver)),
        deliveriesUrl, drainDeliveries(1));

    assertTrue(logged.size() > 0, "a captura de logs deve ver as mensagens");
    List<String> seen = new ArrayList<>(logged);
    seen.add(sweepResponse);
    seen.add(deliveryResponse);
    seen.addAll(workspaceItems().stream().map(Object::toString).toList());
    for (FlociReceiver.Request request : receiver.requests()) {
      seen.add(request.body());
      seen.addAll(request.headers().values());
    }
    assertNoSecret(seen, secret, key);
  }

  /**
   * NOTE: a mensagem de falha não cita o texto, para o teste não copiar o
   * segredo para o relatório.
   */
  private static void assertNoSecret(Collection<String> texts, String secret,
      String key) {
    for (String text : texts) {
      assertFalse(text.contains(secret) || text.contains(key),
          "o segredo ou a chave dele apareceu numa das saídas capturadas");
    }
  }
}
