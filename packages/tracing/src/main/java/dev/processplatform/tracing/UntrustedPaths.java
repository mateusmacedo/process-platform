package dev.processplatform.tracing;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.vertx.core.http.impl.HttpUtils;

/**
 * As rotas chamadas de fora da plataforma, em que o trace recebido não vale.
 *
 * <p>
 * WHY: o roteador normaliza o caminho e, quando há parâmetro de matriz, ainda o
 * decodifica. O caminho que depois de normalizado tem {@code %} ou {@code ;} pode
 * chegar a outra rota, e conta como de fora.
 */
final class UntrustedPaths {

  private final List<Pattern> patterns;

  UntrustedPaths(List<String> templates) {
    this.patterns = templates.stream().map(UntrustedPaths::toPattern).toList();
  }

  boolean covers(String uri) {
    if (patterns.isEmpty()) {
      return false;
    }
    if (uri == null || !uri.startsWith("/")) {
      return true;
    }
    String path = normalize(uri);
    return path == null || isStillEncoded(path) || patterns.stream()
        .anyMatch(pattern -> pattern.matcher(path).matches());
  }

  private static boolean isStillEncoded(String path) {
    return path.indexOf('%') >= 0 || path.indexOf(';') >= 0;
  }

  private static String normalize(String uri) {
    int query = uri.indexOf('?');
    String path = query < 0 ? uri : uri.substring(0, query);
    try {
      return HttpUtils.normalizePath(path);
    } catch (IllegalArgumentException invalidEncoding) {
      return null;
    }
  }

  private static Pattern toPattern(String template) {
    return Pattern.compile(Arrays.stream(template.split("\\*", -1))
        .map(Pattern::quote).collect(Collectors.joining("[^/]+")) + "/?");
  }
}
