package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.process.core.domain.model.ContractFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * O texto inteiro do arquivo que a pessoa trouxe e como lê-lo: um contrato de
 * serviço ({@value #CONTRACT}) ou um exemplo de JSON ({@value #JSON_EXAMPLE}).
 * Sem {@code operations}, o contrato só é listado; com as chaves delas, as
 * escolhidas são convertidas.
 *
 * <p>
 * WHY: o {@code toString} gerado do record levaria o arquivo, que pode ter um
 * segredo, a qualquer log que imprimisse o pedido; este o esconde.
 */
public record ContractReadingRequest(@NotBlank String fileName,
    @NotBlank String content,
    @NotNull @Pattern(regexp = CONTRACT + "|" + JSON_EXAMPLE) @Schema(
        enumeration = {
            CONTRACT, JSON_EXAMPLE}) String kind,
    @Schema(nullable = true) List<@NotBlank String> operations) {

  static final String CONTRACT = "contract";
  static final String JSON_EXAMPLE = "json-example";

  ContractFile file() {
    return new ContractFile(fileName, content,
        JSON_EXAMPLE.equals(kind)
            ? ContractFile.Kind.JSON_EXAMPLE
            : ContractFile.Kind.CONTRACT);
  }

  Set<String> chosen() {
    return operations == null ? Set.of() : Set.copyOf(operations);
  }

  @Override
  public String toString() {
    return "ContractReadingRequest[kind=" + kind + ", operations="
        + chosen().size() + "]";
  }
}
