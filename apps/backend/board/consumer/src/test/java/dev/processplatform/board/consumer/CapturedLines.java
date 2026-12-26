package dev.processplatform.board.consumer;

import java.util.List;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;

/** Guarda as linhas de log que o teste confere, com as chaves do MDC delas. */
public final class CapturedLines extends ExtHandler {

  private final List<ExtLogRecord> lines;

  public CapturedLines(List<ExtLogRecord> lines) {
    this.lines = lines;
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    line.copyMdc();
    lines.add(line);
  }
}
