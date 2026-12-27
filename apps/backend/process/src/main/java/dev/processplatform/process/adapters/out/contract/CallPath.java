package dev.processplatform.process.adapters.out.contract;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.HttpBinding;

/** O caminho de uma operação dentro do serviço. */
final class CallPath {

  private static final Pattern FORBIDDEN = Pattern.compile("[?#\\\\]");
  private static final Set<String> DOTS = Set.of(".", "..");

  private CallPath() {
  }

  /**
   * WHY: a chamada recusa o caminho que sai da raiz do serviço ou que traz
   * consulta; conferido aqui, a pessoa sabe antes de importar.
   */
  static void requireCallable(String path) {
    boolean fromRoot = path.startsWith("/") && !path.startsWith("//");
    if (!fromRoot || FORBIDDEN.matcher(path).find() || leavesItself(path)) {
      throw new OperationRefused("O caminho da operação não é aceito: ele"
          + " começa com uma barra e não tem \"..\", consulta nem \"#\".");
    }
  }

  private static boolean leavesItself(String path) {
    try {
      String decoded = URLDecoder.decode(path, StandardCharsets.UTF_8);
      return Arrays.stream(decoded.split("[/\\\\]")).anyMatch(DOTS::contains);
    } catch (IllegalArgumentException malformed) {
      return true;
    }
  }

  /** Os nomes entre chaves, na ordem do caminho. */
  static Set<String> parametersOf(String path) {
    return new HttpBinding(HttpBinding.Method.GET, path, null, List.of(),
        List.of(), List.of()).pathParameters();
  }
}
