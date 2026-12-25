package dev.processplatform.task.consumer.adapters.in.stream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Optional;
import java.util.Set;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.StreamBatch;
import dev.processplatform.outbox.StreamChanges;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * O handler de lote do DynamoDB Streams na Lambda, escolhido por
 * {@code QUARKUS_LAMBDA_HANDLER=stream}: entrega o lote ao {@link StreamBatch}
 * com as {@link StreamChanges} desta aplicação.
 *
 * <p>
 * NOTE: o handler é por aplicação, e não da lib, porque só a aplicação sabe
 * qual {@link StreamChanges} aplica os registros dela. Como esta aplicação só
 * registra o que lê e não trata fato nenhum, o span é o da execução inteira
 * ({@code process stream}), sem link (ADR 0055); a que passar a tratar um fato
 * o declara em {@link StreamChanges#tracedType}.
 */
@Named(StreamHandler.FUNCTION)
public class StreamHandler implements RequestStreamHandler {

  static final String FUNCTION = "stream";
  private static final Messages FUNCTIONS = Messages
      .withSchemasAndCommands(Set.of(FUNCTION));

  private final StreamBatch batch;

  @Inject
  public StreamHandler(ObjectMapper json, StreamChanges changes) {
    this.batch = new StreamBatch(json, changes);
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    try (MessageSpan span = MessageSpan.process(FUNCTION, Optional.empty(),
        FUNCTIONS)) {
      handled(input, output, span);
    }
  }

  private void handled(InputStream input, OutputStream output,
      MessageSpan span) throws IOException {
    try {
      batch.handle(input, output);
    } catch (IOException | RuntimeException failure) {
      span.failed(failure);
      throw failure;
    }
  }
}
