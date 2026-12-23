package dev.processplatform.run.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtLogRecord;

import dev.processplatform.outbox.LogContext;

/** As linhas que uma classe loga durante o teste, com as chaves de cada uma. */
public final class CapturedLog implements AutoCloseable {

  private final List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
  private final Handler handler = new InMemory(lines);
  private final Logger logger;

  private CapturedLog(Class<?> source) {
    logger = Logger.getLogger(source.getName());
    logger.addHandler(handler);
  }

  public static CapturedLog of(Class<?> source) {
    return new CapturedLog(source);
  }

  /** A linha que começa assim leva o workspace e a operação da mensagem. */
  public void assertCorrelated(String start, String workspace,
      String operation) {
    ExtLogRecord line = lineStartingWith(start);
    assertEquals(workspace, line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals(operation, line.getMdc(LogContext.OPERATION_ID));
  }

  public ExtLogRecord lineStartingWith(String start) {
    return lines.stream()
        .filter(line -> line.getFormattedMessage().startsWith(start))
        .findFirst().orElseThrow(() -> new AssertionError(
            "nenhuma linha começa com: " + start));
  }

  @Override
  public void close() {
    logger.removeHandler(handler);
  }

  /** NOTE: a lista em memória não tem o que descarregar nem fechar. */
  private static final class InMemory extends Handler {

    private final List<ExtLogRecord> lines;

    InMemory(List<ExtLogRecord> lines) {
      this.lines = lines;
    }

    @Override
    public void publish(LogRecord line) {
      ExtLogRecord kept = ExtLogRecord.wrap(line);
      kept.copyMdc();
      lines.add(kept);
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
  }
}
