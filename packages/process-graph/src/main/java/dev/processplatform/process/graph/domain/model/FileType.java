package dev.processplatform.process.graph.domain.model;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Tipo de arquivo que um campo aceita, do catálogo fechado (ADR 0053).
 *
 * <p>
 * WHY: o tipo do conteúdo sai da extensão, e não do que o navegador declara;
 * SVG e HTML ficam fora, porque o navegador os executa.
 */
public enum FileType {
  PDF("pdf", Map.of("pdf", "application/pdf")),
  IMAGE("image", Map.of("jpg", "image/jpeg", "jpeg", "image/jpeg", "png",
      "image/png", "webp", "image/webp")),
  DOCUMENT("document", Map.of("doc", "application/msword", "docx",
      "application/vnd.openxmlformats-officedocument"
          + ".wordprocessingml.document",
      "odt", "application/vnd.oasis.opendocument.text")),
  SPREADSHEET("spreadsheet", Map.of("xls", "application/vnd.ms-excel",
      "xlsx",
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      "ods", "application/vnd.oasis.opendocument.spreadsheet", "csv",
      "text/csv")),
  TEXT("text", Map.of("txt", "text/plain"));

  private final String value;
  private final Map<String, String> mediaTypes;

  FileType(String value, Map<String, String> mediaTypes) {
    this.value = value;
    this.mediaTypes = mediaTypes;
  }

  public String value() {
    return value;
  }

  public Map<String, String> mediaTypes() {
    return mediaTypes;
  }

  public static Optional<FileType> of(String value) {
    for (FileType type : values()) {
      if (type.value.equals(value)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }

  /** O tipo do conteúdo pela extensão do nome; vazio quando não é deste. */
  public Optional<String> mediaTypeOf(String name) {
    int dot = name.lastIndexOf('.');
    if (dot < 1) {
      return Optional.empty();
    }
    String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
    return Optional.ofNullable(mediaTypes.get(extension));
  }
}
