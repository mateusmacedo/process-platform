package dev.processplatform.process.adapters.in.rest;

import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.logging.Formatter;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.StreamHandler;

/** As linhas de log de um trecho do teste, com os parâmetros e a pilha. */
final class CapturedLog {

  private final ByteArrayOutputStream logged = new ByteArrayOutputStream();
  private final StreamHandler capture = new StreamHandler(logged,
      new Formatter() {

        @Override
        public String format(LogRecord entry) {
          return textOf(entry) + System.lineSeparator();
        }
      });

  private final Logger source;

  private CapturedLog(String category) {
    source = Logger.getLogger(category);
  }

  static CapturedLog start() {
    return startOf("");
  }

  /** As linhas de uma categoria, inclusive a que não sobe para a raiz. */
  static CapturedLog startOf(String category) {
    CapturedLog log = new CapturedLog(category);
    log.source.addHandler(log.capture);
    return log;
  }

  /** Uma linha do próprio teste, que prova que a captura está ligada. */
  void mark(String line) {
    Logger.getLogger(CapturedLog.class.getName()).warning(line);
  }

  void stop() {
    source.removeHandler(capture);
  }

  String text() {
    capture.flush();
    return logged.toString(StandardCharsets.UTF_8);
  }

  private static String textOf(LogRecord entry) {
    StringWriter text = new StringWriter();
    text.append(entry.getMessage()).append(' ')
        .append(Arrays.deepToString(entry.getParameters()));
    if (entry.getThrown() != null) {
      entry.getThrown().printStackTrace(new PrintWriter(text));
    }
    return text.toString();
  }
}
