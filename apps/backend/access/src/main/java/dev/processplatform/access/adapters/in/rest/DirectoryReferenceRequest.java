package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.DirectoryReference;
import dev.processplatform.access.core.domain.model.ReferenceKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Uma referência ao diretório. {@code sameUnitAs} é opcional e recorta o
 * resultado a quem também está numa unidade dessa pessoa.
 */
public record DirectoryReferenceRequest(@NotBlank String kind,
    @NotEmpty @Size(
        max = DirectoryReference.MAX_VALUES) List<@NotBlank @Size(
            max = DirectoryReferenceRequest.MAX_LENGTH) String> values,
    @Size(max = DirectoryReferenceRequest.MAX_LENGTH) String sameUnitAs) {

  /** WHY: o maior valor aceito é um e-mail, que tem até 320 caracteres. */
  static final int MAX_LENGTH = 320;

  DirectoryReference reference() {
    return new DirectoryReference(ReferenceKind.fromCode(kind), values,
        sameUnitAs);
  }
}
