package dev.processplatform.task.adapters.in.rest;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;

/** As linhas que uma categoria de log registra enquanto o teste roda. */
final class AccessLines extends ExtHandler {

  private final Logger logger;
  private final List<ExtLogRecord> records = new CopyOnWriteArrayList<>();

  AccessLines(String category) {
    logger = Logger.getLogger(category);
  }

  void start() {
    setLevel(Level.ALL);
    logger.addHandler(this);
  }

  void stop() {
    logger.removeHandler(this);
  }

  List<ExtLogRecord> with(String part) {
    return records.stream()
        .filter(line -> line.getFormattedMessage().contains(part)).toList();
  }

  List<String> messages() {
    return records.stream().map(ExtLogRecord::getFormattedMessage).toList();
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    line.copyMdc();
    records.add(line);
  }
}
