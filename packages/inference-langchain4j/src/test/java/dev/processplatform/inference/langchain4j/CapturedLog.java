package dev.processplatform.inference.langchain4j;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Tudo o que sai pelo java.util.logging, em qualquer nível, e pela saída padrão
 * enquanto está aberto.
 */
final class CapturedLog extends Handler implements AutoCloseable {

  private final List<LogRecord> records = new CopyOnWriteArrayList<>();
  private final ByteArrayOutputStream console = new ByteArrayOutputStream();
  private final PrintStream out = System.out;
  private final PrintStream err = System.err;
  private final Logger root = Logger.getLogger("");
  private final Level before = root.getLevel();

  CapturedLog() {
    setLevel(Level.ALL);
    root.setLevel(Level.ALL);
    root.addHandler(this);
    PrintStream capture = new PrintStream(console, true,
        StandardCharsets.UTF_8);
    System.setOut(capture);
    System.setErr(capture);
  }

  // WHY: o log interno do JDK e o do servidor de teste não são do adaptador.
  @Override
  public void publish(LogRecord record) {
    String name = String.valueOf(record.getLoggerName());
    if (!name.startsWith("sun.") && !name.startsWith("com.sun.")
        && !name.startsWith("jdk.") && !name.startsWith("java.")) {
      records.add(record);
    }
  }

  String text() {
    StringBuilder all = new StringBuilder(
        console.toString(StandardCharsets.UTF_8));
    for (LogRecord record : records) {
      all.append(render(record)).append('\n');
    }
    return all.toString();
  }

  List<String> warnings() {
    return records.stream()
        .filter(record -> record.getLevel().intValue() >= Level.WARNING
            .intValue())
        .map(CapturedLog::render)
        .toList();
  }

  private static String render(LogRecord record) {
    StringWriter text = new StringWriter();
    text.append(record.getLevel().getName()).append(' ')
        .append(new SimpleFormatter().formatMessage(record)).append(' ')
        .append(Arrays.toString(record.getParameters()));
    if (record.getThrown() != null) {
      record.getThrown().printStackTrace(new PrintWriter(text));
    }
    return text.toString();
  }

  @Override
  public void flush() {
    System.out.flush();
  }

  @Override
  public void close() {
    root.removeHandler(this);
    root.setLevel(before);
    System.setOut(out);
    System.setErr(err);
  }
}
