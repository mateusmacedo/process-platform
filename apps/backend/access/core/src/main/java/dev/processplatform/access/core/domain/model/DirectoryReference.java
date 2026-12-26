package dev.processplatform.access.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import dev.processplatform.access.core.AccessError;

/**
 * O que quem consulta o diretório escreveu para dizer quem responde por um
 * trabalho: a pessoa pelo id ou pelo e-mail; o papel, o grupo, o cargo e a
 * unidade pelo id ou pelo nome.
 *
 * <p>
 * NOTE: {@code sameUnitAs} é {@code null} quando não há recorte; com ele, vale
 * só quem também está numa unidade dessa pessoa, citada pelo id ou pelo e-mail.
 */
public record DirectoryReference(ReferenceKind kind, List<String> values,
    String sameUnitAs) {

  /** WHY: uma tarefa tem até 20 candidatos; mais do que isso não seria usado. */
  public static final int MAX_VALUES = 20;

  public DirectoryReference {
    Objects.requireNonNull(kind, "kind");
    values = values.stream().map(DirectoryReference::requireText).distinct()
        .toList();
    if (values.isEmpty() || values.size() > MAX_VALUES) {
      throw AccessError.invalidInput(
          "A referência leva de 1 a " + MAX_VALUES + " valores");
    }
    sameUnitAs = sameUnitAs == null ? null : requireText(sameUnitAs);
  }

  /** As pessoas citadas pelo id ou pelo e-mail, no valor ou no recorte. */
  public Stream<String> peopleCited() {
    Stream<String> cited = kind == ReferenceKind.PERSON
        ? values.stream()
        : Stream.empty();
    return Stream.concat(cited, Stream.ofNullable(sameUnitAs));
  }

  /**
   * WHY: o texto vazio é recusado, e não ignorado: sem o recorte que quem
   * escreveu pediu, a tarefa iria a gente demais.
   */
  private static String requireText(String text) {
    if (text == null || text.isBlank()) {
      throw AccessError
          .invalidInput("A referência ao diretório não pode ser vazia");
    }
    return text.strip();
  }
}
