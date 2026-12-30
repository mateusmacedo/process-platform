package dev.processplatform.access.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;

import dev.processplatform.outbox.LogContext;

/** As linhas que uma classe loga durante o teste, com as chaves de cada uma. */
public final class CapturedLog implements AutoCloseable {

  private final List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
  private final Handler handler = new InMemory(lines);
  private final Logger logger;

  private CapturedLog(String source) {
    logger = Logger.getLogger(source);
    logger.addHandler(handler);
  }

  public static CapturedLog of(Class<?> source) {
    return new CapturedLog(source.getName());
  }

  /** As linhas de todas as classes do serviço e das libs dele. */
  public static CapturedLog ofTheService() {
    return new CapturedLog("dev.processplatform");
  }

  public List<ExtLogRecord> lines() {
    return List.copyOf(lines);
  }

  /** As linhas desta operação, que levam também o workspace dela. */
  List<String> linesOf(String workspace, String operation) {
    List<ExtLogRecord> found = lines.stream().filter(line -> operation
        .equals(line.getMdc(LogContext.OPERATION_ID))).toList();
    for (ExtLogRecord line : found) {
      assertEquals(workspace, line.getMdc(LogContext.WORKSPACE_ID));
      assertEquals("INFO", line.getLevel().getName());
    }
    return found.stream().map(ExtLogRecord::getFormattedMessage).toList();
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
