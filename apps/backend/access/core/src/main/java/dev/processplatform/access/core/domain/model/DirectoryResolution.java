package dev.processplatform.access.core.domain.model;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * O que uma {@link DirectoryReference} achou no diretório: os ids, do tipo que
 * {@code kind} diz.
 *
 * <p>
 * NOTE: {@code gap} é {@code null} quando a referência inteira foi achada. Ele
 * pode vir junto com ids: uma parte dos valores existe e a outra não.
 */
public record DirectoryResolution(ReferenceKind kind, List<String> ids,
    Gap gap) {

  /** O que faltou na consulta; o código é contrato da API. */
  public enum Gap {
    /** Algum valor não é de ninguém nem de nada deste workspace. */
    UNKNOWN_REFERENCE("unknown_reference"),
    /** Tudo existe, mas não sobrou nenhuma pessoa ativa. */
    NO_MEMBER("no_member");

    private final String code;

    Gap(String code) {
      this.code = code;
    }

    public String code() {
      return code;
    }
  }

  public DirectoryResolution {
    Objects.requireNonNull(kind, "kind");
    ids = List.copyOf(ids);
  }

  static DirectoryResolution complete(ReferenceKind kind,
      Collection<String> ids) {
    return new DirectoryResolution(kind, List.copyOf(ids),
        ids.isEmpty() ? Gap.NO_MEMBER : null);
  }

  static DirectoryResolution partial(ReferenceKind kind,
      Collection<String> ids) {
    return new DirectoryResolution(kind, List.copyOf(ids),
        Gap.UNKNOWN_REFERENCE);
  }

  public boolean ofPeople() {
    return kind == ReferenceKind.PERSON;
  }

  /** Só com as pessoas que podem agir. */
  public DirectoryResolution among(Set<String> people) {
    List<String> remaining = ids.stream().filter(people::contains).toList();
    return gap == Gap.UNKNOWN_REFERENCE
        ? partial(kind, remaining)
        : complete(kind, remaining);
  }
}
