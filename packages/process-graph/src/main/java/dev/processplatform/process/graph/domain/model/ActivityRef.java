package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uma versão de atividade do catálogo, pelo nome e pelo número, escrita no
 * bloco como {@code <nome>.v<versão>} (por exemplo {@code http.request.v1}),
 * o mesmo nome com que o worker a serve (ADR 0044).
 */
public record ActivityRef(String name, int version) {

  private static final Pattern WRITTEN = Pattern
      .compile("^(\\S+)\\.v([1-9]\\d{0,8})$");
  private static final String VERSION_MARK = ".v";

  public ActivityRef {
    Objects.requireNonNull(name, "name");
    if (name.isBlank()) {
      throw new IllegalArgumentException("a atividade precisa de um nome");
    }
    if (version < 1) {
      throw new IllegalArgumentException(
          "a versão da atividade começa em 1: " + version);
    }
  }

  /** A versão escrita no bloco, ou vazio quando o texto não tem a forma. */
  public static Optional<ActivityRef> parse(String written) {
    if (written == null) {
      return Optional.empty();
    }
    Matcher matcher = WRITTEN.matcher(written);
    if (!matcher.matches()) {
      return Optional.empty();
    }
    int version = Integer.parseInt(matcher.group(2));
    return Optional.of(new ActivityRef(matcher.group(1), version));
  }

  /** Como o bloco grava a versão e o worker a nomeia. */
  public String text() {
    return name + VERSION_MARK + version;
  }
}
