package dev.processplatform.process.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.Names;

/**
 * O que a pessoa manda guardar, já dentro dos limites: nome de 1 a 80
 * caracteres, até 200 respostas e até 64 KiB de conteúdo.
 *
 * <p>
 * NOTE: nenhuma recusa repete o nome ou os valores, que podem ser pessoais.
 */
public record SampleData(String name, String content, int answers) {

  public static final int MAX_NAME_LENGTH = 80;
  public static final int MAX_ANSWERS = 200;
  public static final int MAX_BYTES = 64 * 1024;

  private static final String BAD_NAME = "O nome do conjunto precisa ter de 1 a "
      + MAX_NAME_LENGTH + " caracteres.";
  private static final String TOO_MANY_ANSWERS = "O conjunto guarda no máximo "
      + MAX_ANSWERS + " respostas.";
  private static final String TOO_LARGE = "O conjunto passa de 64 KiB.";

  public SampleData {
    Objects.requireNonNull(content, "content");
    name = name == null ? "" : Names.trim(name);
    if (name.isEmpty()
        || name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) {
      throw ProcessError.invalidInput(BAD_NAME);
    }
    if (answers > MAX_ANSWERS) {
      throw ProcessError.invalidInput(TOO_MANY_ANSWERS);
    }
    if (content.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      throw ProcessError.sampleSetTooLarge(TOO_LARGE);
    }
  }
}
