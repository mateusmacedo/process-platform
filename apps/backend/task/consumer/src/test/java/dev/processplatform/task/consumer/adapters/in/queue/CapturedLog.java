package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;

/**
 * As linhas que uma classe loga durante o teste, com as chaves de cada uma.
 *
 * <p>
 * NOTE: sem o Quarkus no ar, a linha de nível INFO não chega ao coletor sem o
 * nível ligado aqui.
 */
final class CapturedLog implements AutoCloseable {

  private final List<ExtLogRecord> lines = new CopyOnWriteArrayList<>();
  private final Handler handler = new InMemory(lines);
  private final Logger logger;
  private final Level before;

  private CapturedLog(Class<?> source) {
    logger = Logger.getLogger(source.getName());
    before = logger.getLevel();
    logger.setLevel(Level.INFO);
    logger.addHandler(handler);
  }

  static CapturedLog of(Class<?> source) {
    return new CapturedLog(source);
  }

  List<ExtLogRecord> startingWith(String start) {
    return lines.stream()
        .filter(line -> line.getFormattedMessage().startsWith(start))
        .toList();
  }

  @Override
  public void close() {
    logger.removeHandler(handler);
    logger.setLevel(before);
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
