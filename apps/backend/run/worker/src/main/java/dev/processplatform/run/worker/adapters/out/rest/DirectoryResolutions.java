package dev.processplatform.run.worker.adapters.out.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** O que o diretório achou, uma resposta por referência, na ordem delas. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DirectoryResolutions(List<Resolution> resolutions) {

  /**
   * Os ids de uma referência e o que faltou nela: {@code unknown_reference}
   * ou {@code no_member}. {@code gap} falta ({@code null}) quando tudo foi
   * achado, e pode vir junto com ids.
   */
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Resolution(String kind, List<String> ids, String gap) {

    public Resolution {
      ids = List.copyOf(ids);
    }
  }

  public DirectoryResolutions {
    resolutions = List.copyOf(resolutions);
  }
}
