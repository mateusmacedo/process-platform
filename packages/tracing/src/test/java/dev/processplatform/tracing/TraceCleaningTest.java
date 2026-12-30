package dev.processplatform.tracing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.opentelemetry.sdk.autoconfigure.AutoConfiguredOpenTelemetrySdk;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;
import org.junit.jupiter.api.Test;

// NOTE: que a limpeza entra no exportador OTLP é provado em cada aplicação, com
// o receptor de mentira das fixtures.
class TraceCleaningTest {

  @Test
  void saysAtTheStartThatTheCleaningIsOn() {
    List<String> written = new CopyOnWriteArrayList<>();
    ExtHandler lines = new ExtHandler() {
      @Override
      protected void doPublish(ExtLogRecord line) {
        written.add(line.getFormattedMessage());
      }
    };
    Logger log = Logger.getLogger(TraceCleaning.class.getName());
    Level before = log.getLevel();
    log.setLevel(Level.INFO);
    log.addHandler(lines);

    new TraceCleaning().customize(AutoConfiguredOpenTelemetrySdk.builder());

    log.removeHandler(lines);
    log.setLevel(before);
    assertEquals(List.of(
        "trace_cleaning_enabled attributes=" + SpanCleaning.attributes()),
        written);
  }
}
