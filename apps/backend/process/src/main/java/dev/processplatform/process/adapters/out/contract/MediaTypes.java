package dev.processplatform.process.adapters.out.contract;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Os tipos de conteúdo que a chamada envia e os que ela sabe ler. */
final class MediaTypes {

  private static final String JSON_SUFFIX = "+json";
  private static final Set<String> ANY = Set.of("*/*", "application/*");

  private MediaTypes() {
  }

  /** O tipo do corpo do pedido, com preferência para o JSON. */
  static Optional<String> sent(Collection<String> declared) {
    return declared.stream().filter(MediaTypes::isJson).findFirst()
        .or(() -> declared.stream().filter(MediaTypes::isForm).findFirst());
  }

  /** O tipo da resposta que a chamada sabe ler. */
  static Optional<String> answered(Collection<String> declared) {
    return declared.stream().filter(
        type -> isJson(type) || plain(type).endsWith(JSON_SUFFIX)).findFirst();
  }

  /** O cabeçalho que a chamada envia para o tipo escolhido em {@link #sent}. */
  static String headerFor(String chosen) {
    return isForm(chosen) ? ServiceOperation.FORM : ServiceOperation.JSON;
  }

  private static boolean isJson(String type) {
    return ServiceOperation.JSON.equals(plain(type))
        || ANY.contains(plain(type));
  }

  private static boolean isForm(String type) {
    return ServiceOperation.FORM.equals(plain(type));
  }

  /** O tipo sem parâmetros, como {@code charset}. */
  private static String plain(String type) {
    int parameters = type.indexOf(';');
    String name = parameters < 0 ? type : type.substring(0, parameters);
    return name.strip().toLowerCase(Locale.ROOT);
  }
}
