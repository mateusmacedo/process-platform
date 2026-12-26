package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import dev.processplatform.access.core.domain.model.DirectoryReference;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** As referências de uma tarefa; a resposta segue a mesma ordem. */
public record DirectoryResolutionsRequest(@NotEmpty @Size(
    max = DirectoryResolutionsRequest.MAX_REFERENCES) List<@NotNull @Valid DirectoryReferenceRequest> references) {

  /** WHY: uma tarefa tem até 20 candidatos no desenho. */
  static final int MAX_REFERENCES = 20;

  List<DirectoryReference> toReferences() {
    return references.stream().map(DirectoryReferenceRequest::reference)
        .toList();
  }
}
