package dev.processplatform.board.consumer.adapters.in.stream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.StreamBatch;
import dev.processplatform.outbox.StreamChanges;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * O handler de lote do DynamoDB Streams na Lambda, escolhido por
 * {@code QUARKUS_LAMBDA_HANDLER=stream}: entrega o lote ao {@link StreamBatch}
 * com as {@link StreamChanges} desta aplicação, cada fato no span dele
 * ({@link TracedFacts}).
 *
 * <p>
 * NOTE: o handler é por aplicação, e não da lib, porque só a aplicação sabe
 * qual {@link StreamChanges} aplica os registros dela.
 */
@Named("stream")
public class StreamHandler implements RequestStreamHandler {

  private final StreamBatch batch;

  @Inject
  public StreamHandler(ObjectMapper json, StreamChanges changes) {
    this.batch = new StreamBatch(json, new TracedFacts(changes));
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    batch.handle(input, output);
  }
}
