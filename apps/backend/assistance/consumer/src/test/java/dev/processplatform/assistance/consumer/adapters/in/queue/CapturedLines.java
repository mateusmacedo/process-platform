package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;

/** As linhas de log de uma categoria, com o MDC de cada uma. */
public final class CapturedLines extends ExtHandler implements AutoCloseable {

  private final Logger logger;
  private final List<ExtLogRecord> records = new CopyOnWriteArrayList<>();

  private CapturedLines(String category) {
    logger = Logger.getLogger(category);
  }

  public static CapturedLines of(String category) {
    CapturedLines lines = new CapturedLines(category);
    lines.setLevel(Level.ALL);
    lines.logger.addHandler(lines);
    return lines;
  }

  public List<String> all() {
    return records.stream()
        .map(line -> line.getFormattedMessage() + " " + line.getMdcCopy())
        .toList();
  }

  public List<String> containing(String part) {
    return all().stream().filter(line -> line.contains(part)).toList();
  }

  public List<String> atLevel(Level level) {
    return records.stream()
        .filter(line -> line.getLevel().intValue() == level.intValue())
        .map(ExtLogRecord::getFormattedMessage).toList();
  }

  /** A linha inteira, com a exceção que o logger receberia junto. */
  public List<String> everything() {
    return records.stream().map(CapturedLines::withThrown).toList();
  }

  private static String withThrown(ExtLogRecord line) {
    StringBuilder text = new StringBuilder(line.getFormattedMessage())
        .append(' ').append(line.getMdcCopy());
    for (Throwable cause = line.getThrown(); cause != null; cause = cause
        .getCause()) {
      text.append(' ').append(cause);
    }
    return text.toString();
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
