package dev.processplatform.inference;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Uma chamada escrita de antemão. O nome e os argumentos saem como estão, para
 * também roteirizar ferramenta inexistente e argumento fora da forma.
 */
public record ScriptedCall(String name, Map<String, Object> arguments) {

  public ScriptedCall {
    Objects.requireNonNull(name, "name");
    arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
  }
}
