package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.vertx.core.json.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CleaningSpanExporterTest {

  private static final String SECRET = "cartão de ana@example.com";

  private final RecordingExporter delegate = new RecordingExporter();
  private final SpanExporter exporter = new CleaningSpanExporter(delegate);
  private final Lines lines = new Lines();

  @BeforeEach
  void captureTheLog() {
    Logger.getLogger(CleaningSpanExporter.class.getName()).addHandler(lines);
  }

  @AfterEach
  void stopCapturing() {
    Logger.getLogger(CleaningSpanExporter.class.getName())
        .removeHandler(lines);
  }

  @Test
  void handsOverOnlyCleanedSpans() {
    CompletableResultCode result = exporter
        .export(List.of(CaseSpan.named("GET /pessoas?token=segredo")));

    assertTrue(result.isSuccess());
    assertEquals(List.of("GET /pessoas"), delegate.names());
    assertTrue(lines.written.isEmpty(), () -> lines.written.toString());
  }

  @Test
  void dropsOnlyTheSpansThatFailAndWarnsOncePerBatch() {
    CompletableResultCode result = exporter.export(List.of(
        CaseSpan.named("primeiro"), broken(), broken(),
        CaseSpan.named("segundo")));

    assertTrue(result.isSuccess());
    assertEquals(List.of("primeiro", "segundo"), delegate.names());
    assertEquals(List.of("span_cleaning_failed dropped=2 cause="
        + IllegalStateException.class.getName()), lines.written);
  }

  @Test
  void failsTheBatchWithoutCallingTheExporterWhenEverySpanFails() {
    CompletableResultCode result = exporter.export(List.of(broken()));

    assertFalse(result.isSuccess());
    assertEquals(0, delegate.batches);
    assertFalse(lines.written.toString().contains(SECRET));
  }

  @Test
  void passesFlushAndShutdownOn() {
    assertTrue(exporter.flush().isSuccess());
    assertTrue(exporter.shutdown().isSuccess());
    assertEquals(1, delegate.flushes);
    assertEquals(1, delegate.shutdowns);
  }

  private static SpanData broken() {
    return new CaseSpan(new JsonObject()) {
      @Override
      public String getName() {
        throw new IllegalStateException(SECRET);
      }
    };
  }

  private static final class Lines extends ExtHandler {

    private final List<String> written = new CopyOnWriteArrayList<>();

    @Override
    protected void doPublish(ExtLogRecord line) {
      written.add(line.getFormattedMessage());
    }
  }

  private static final class RecordingExporter implements SpanExporter {

    private final List<SpanData> spans = new ArrayList<>();
    private int batches;
    private int flushes;
    private int shutdowns;

    List<String> names() {
      return spans.stream().map(SpanData::getName).toList();
    }

    @Override
    public CompletableResultCode export(Collection<SpanData> batch) {
      batches++;
      spans.addAll(batch);
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode flush() {
      flushes++;
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode shutdown() {
      shutdowns++;
      return CompletableResultCode.ofSuccess();
    }
  }
}
