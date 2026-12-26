package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Os limites da estrutura de um item de dados. A validação do processo e a
 * conversão de um JSON Schema trazido de fora usam os mesmos: o que a
 * conversão entrega nunca é recusado depois pela validação.
 */
public final class StructureLimits {

  /** Os campos de um mesmo objeto, na raiz ou em qualquer nível. */
  public static final int MAX_FIELDS = 30;

  /** Os níveis de campos; os da raiz são o primeiro. */
  public static final int MAX_DEPTH = 5;

  /** Os campos da estrutura inteira, contados os de dentro. */
  public static final int MAX_TOTAL_FIELDS = 200;

  public static final int MAX_NAME = 40;
  public static final int MAX_TITLE = 80;
  public static final int MAX_OPTIONS = 50;
  public static final int MAX_OPTION = 80;

  private static final Pattern NAME = Pattern.compile("\\w+");

  private StructureLimits() {
  }

  /** Se o nome serve: letras sem acento, números e {@code _}. */
  public static boolean acceptsName(String name) {
    return name.length() <= MAX_NAME && NAME.matcher(name).matches();
  }

  /** Se as opções cabem em número e em tamanho; nenhuma opção também cabe. */
  public static boolean acceptsOptions(List<String> options) {
    return options.size() <= MAX_OPTIONS && options.stream()
        .allMatch(option -> option.length() <= MAX_OPTION);
  }
}
