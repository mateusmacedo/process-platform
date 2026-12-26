package dev.processplatform.run.worker.adapters.out.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * As referências que uma tarefa manda ao diretório do {@code access}, uma por
 * candidato. {@code values} são ids, nomes ou, na pessoa, o e-mail;
 * {@code sameUnitAs}, o id ou o e-mail da pessoa do recorte, falta sem ele.
 */
public record DirectoryReferences(List<Reference> references) {

  /** Um candidato, pelo tipo e pelos valores que dizem quem é. */
  public record Reference(String kind, List<String> values,
      @JsonInclude(JsonInclude.Include.NON_NULL) String sameUnitAs) {

    public Reference {
      values = List.copyOf(values);
    }
  }

  public DirectoryReferences {
    references = List.copyOf(references);
  }
}
