package dev.processplatform.tracing.fixtures;

import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;

/** As linhas do log de acesso, com os identificadores de cada pedido. */
public final class RequestLines extends ExtHandler {

  private static final Logger ACCESS_LOG = Logger
      .getLogger("io.quarkus.http.access-log");

  private final BlockingQueue<Line> lines = new LinkedBlockingQueue<>();

  /** {@code code} falta ({@code null}) no pedido que não foi recusado. */
  public record Line(String requestId, String traceId, String code) {
  }

  public static RequestLines capture() {
    RequestLines captured = new RequestLines();
    ACCESS_LOG.addHandler(captured);
    return captured;
  }

  /** A linha do pedido do trace, esperada por até 5 s. */
  public Line lineOf(String traceId) {
    long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
    try {
      while (System.nanoTime() < deadline) {
        Line line = lines.poll(300, TimeUnit.MILLISECONDS);
        if (line != null && traceId.equals(line.traceId())) {
          return line;
        }
      }
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
    throw new AssertionError("o pedido não deixou linha no log de acesso");
  }

  public void release() {
    ACCESS_LOG.removeHandler(this);
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    lines.add(new Line(line.getMdc("requestId"), line.getMdc("traceId"),
        line.getMdc("code")));
  }
}
