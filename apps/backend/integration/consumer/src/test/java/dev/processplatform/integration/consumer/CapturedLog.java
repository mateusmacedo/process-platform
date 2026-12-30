package dev.processplatform.integration.consumer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;

/** As linhas que uma classe registra enquanto o teste roda. */
public final class CapturedLog extends ExtHandler {

  private final Logger logger;
  private final List<String> lines = new CopyOnWriteArrayList<>();

  private CapturedLog(Class<?> source) {
    logger = Logger.getLogger(source.getName());
  }

  public static CapturedLog of(Class<?> source) {
    CapturedLog captured = new CapturedLog(source);
    captured.logger.addHandler(captured);
    return captured;
  }

  public List<String> messages() {
    return List.copyOf(lines);
  }

  @Override
  public void close() {
    logger.removeHandler(this);
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    lines.add(line.getFormattedMessage());
  }
}
