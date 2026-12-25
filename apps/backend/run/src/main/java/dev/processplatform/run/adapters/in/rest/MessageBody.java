package dev.processplatform.run.adapters.in.rest;

import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A mensagem que a pessoa manda à espera de uma ativação: a ativação, o nome
 * da mensagem e os valores da carga pelo nome do campo, que podem faltar.
 *
 * <p>
 * NOTE: aqui só a forma de cada valor é conferida; o campo que não é do tipo da
 * estrutura declarada fica de fora na execução que recebe.
 */
public record MessageBody(@NotBlank @Size(max = 200) String activationId,
    @NotBlank @Size(max = 500) String messageName,
    @Schema(nullable = true) Map<String, FieldValue> values) {
}
