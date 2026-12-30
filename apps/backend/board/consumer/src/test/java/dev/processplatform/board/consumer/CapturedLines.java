package dev.processplatform.board.consumer;

import java.util.List;
import java.util.logging.Logger;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;

/** Guarda as linhas de log que o teste confere, com as chaves do MDC delas. */
public final class CapturedLines extends ExtHandler {

  private final List<ExtLogRecord> lines;

  private Logger attachedTo;

  public CapturedLines(List<ExtLogRecord> lines) {
    this.lines = lines;
  }

  /** Captura as linhas do logger até o fechamento. */
  public static CapturedLines capture(Logger logger, List<ExtLogRecord> lines) {
    CapturedLines captured = new CapturedLines(lines);
    captured.attachedTo = logger;
    logger.addHandler(captured);
    return captured;
  }

  @Override
  public void close() {
    if (attachedTo != null) {
      attachedTo.removeHandler(this);
    }
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    line.copyMdc();
    lines.add(line);
  }
}
