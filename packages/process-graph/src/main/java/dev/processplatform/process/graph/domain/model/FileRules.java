package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * O que um campo de arquivo aceita (ADR 0053): os tipos do catálogo e o
 * tamanho máximo, em bytes.
 *
 * <p>
 * NOTE: o desenho em edição pode ter tipos desconhecidos, nenhum tipo ou um
 * tamanho fora do limite; a validação do {@code process} os aponta, e nenhum
 * arquivo serve num campo assim.
 */
public record FileRules(List<String> types, int maxBytes) {

  /** O maior arquivo que passa pelo BFF em base64, 500 KB. */
  public static final int MAX_BYTES = 512_000;

  public FileRules {
    types = types == null ? List.of() : List.copyOf(types);
  }

  public boolean hasKnownTypes() {
    return !types.isEmpty()
        && types.stream().allMatch(type -> FileType.of(type).isPresent());
  }

  public boolean hasValidSize() {
    return maxBytes >= 1 && maxBytes <= MAX_BYTES;
  }

  /** O tipo do conteúdo de um arquivo com esse nome; vazio se não serve. */
  public Optional<String> mediaTypeOf(String name) {
    return types.stream().map(FileType::of).flatMap(Optional::stream)
        .map(type -> type.mediaTypeOf(name)).flatMap(Optional::stream)
        .findFirst();
  }

  public boolean accepts(FileReference file) {
    return hasValidSize() && file.size() <= maxBytes
        && mediaTypeOf(file.name()).filter(file.mediaType()::equals)
            .isPresent();
  }
}
