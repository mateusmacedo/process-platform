package dev.processplatform.tracing.fixtures;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jboss.logmanager.ExtHandler;
import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Logger;

/** As linhas de medida (EMF) que a aplicação escreve durante o teste. */
public final class MeasureLines extends ExtHandler {

  private static final Logger MEASURES = Logger
      .getLogger("dev.processplatform.metrics");

  private final List<String> lines = new CopyOnWriteArrayList<>();

  public static MeasureLines capture() {
    MeasureLines captured = new MeasureLines();
    MEASURES.addHandler(captured);
    return captured;
  }

  /** As linhas da medida com esse nome, na ordem em que saíram. */
  public List<String> of(String metric) {
    return lines.stream()
        .filter(line -> line.contains("\"Name\":\"" + metric + "\"")).toList();
  }

  @Override
  public void close() {
    MEASURES.removeHandler(this);
  }

  @Override
  protected void doPublish(ExtLogRecord line) {
    lines.add(line.getFormattedMessage());
  }
}
