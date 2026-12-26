package dev.processplatform.run.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;

import dev.processplatform.outbox.LogContext;

/** As linhas que uma classe loga durante o teste, com as chaves de cada uma. */
public final class CapturedLog implements AutoCloseable {

  private final List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
  private final Handler handler = new InMemory(lines);
  private final Logger logger;

  private CapturedLog(String category) {
    logger = Logger.getLogger(category);
    logger.addHandler(handler);
  }

  public static CapturedLog of(Class<?> source) {
    return new CapturedLog(source.getName());
  }

  /** As linhas de uma categoria que não é uma classe, como a das medidas. */
  public static CapturedLog of(String category) {
    return new CapturedLog(category);
  }

  /** A linha que começa assim leva o workspace e a operação da mensagem. */
  public void assertCorrelated(String start, String workspace,
      String operation) {
    ExtLogRecord line = lineStartingWith(start);
    assertEquals(workspace, line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals(operation, line.getMdc(LogContext.OPERATION_ID));
  }

  /** O texto de cada linha, na ordem. */
  public List<String> messages() {
    return lines.stream().map(ExtLogRecord::getFormattedMessage).toList();
  }

  public List<String> messagesStartingWith(String start) {
    return messages().stream().filter(line -> line.startsWith(start))
        .toList();
  }

  public List<ExtLogRecord> warnings() {
    return lines.stream().filter(line -> line.getLevel() == Level.WARN)
        .toList();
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

  private static final class InMemory extends ExtHandler {

    private final List<ExtLogRecord> lines;

    InMemory(List<ExtLogRecord> lines) {
      this.lines = lines;
    }

    @Override
    protected void doPublish(ExtLogRecord line) {
      line.copyMdc();
      lines.add(line);
    }
  }
}
