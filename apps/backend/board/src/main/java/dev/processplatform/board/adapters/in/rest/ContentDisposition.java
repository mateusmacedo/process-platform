package dev.processplatform.board.adapters.in.rest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * O {@code Content-Disposition} que manda o navegador baixar o arquivo, com o
 * nome dele (RFC 6266): {@code filename} em ASCII, para quem não entende o
 * resto, e {@code filename*} com o nome inteiro em UTF-8 (RFC 8187).
 */
final class ContentDisposition {

  private ContentDisposition() {
  }

  static String attachment(String fileName) {
    return "attachment; filename=\"" + asciiFallback(fileName)
        + "\"; filename*=UTF-8''" + percentEncoded(fileName);
  }

  private static String asciiFallback(String fileName) {
    StringBuilder ascii = new StringBuilder(fileName.length());
    for (char character : fileName.toCharArray()) {
      boolean printable = character >= ' ' && character <= '~';
      boolean quoting = character == '"' || character == '\\';
      ascii.append(printable && !quoting ? character : '_');
    }
    return ascii.toString();
  }

  /**
   * NOTE: o {@code URLEncoder} é o de formulário: troca o espaço por
   * {@code +} e deixa o {@code *}, que a RFC 8187 pede codificados.
   */
  private static String percentEncoded(String fileName) {
    return URLEncoder.encode(fileName, StandardCharsets.UTF_8)
        .replace("+", "%20").replace("*", "%2A");
  }
}
