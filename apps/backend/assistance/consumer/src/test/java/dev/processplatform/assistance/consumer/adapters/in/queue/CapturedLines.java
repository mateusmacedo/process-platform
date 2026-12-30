package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;

/** As linhas de log de uma categoria, com o MDC de cada uma. */
final class CapturedLines extends ExtHandler implements AutoCloseable {

  private final Logger logger;
  private final List<ExtLogRecord> records = new CopyOnWriteArrayList<>();

  private CapturedLines(String category) {
    logger = Logger.getLogger(category);
  }

  static CapturedLines of(String category) {
    CapturedLines lines = new CapturedLines(category);
    lines.setLevel(Level.ALL);
    lines.logger.addHandler(lines);
    return lines;
  }

  List<String> all() {
    return records.stream()
        .map(line -> line.getFormattedMessage() + " " + line.getMdcCopy())
        .toList();
  }

  List<String> containing(String part) {
    return all().stream().filter(line -> line.contains(part)).toList();
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    line.copyMdc();
    records.add(line);
  }

  @Override
  public void close() {
    logger.removeHandler(this);
  }
}
