package dev.processplatform.run.adapters.in.rest;

import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.domain.model.CheckOverride;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.TaskForm;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A resolução que a pessoa pede para um incidente (ADR 0043): repetir a etapa
 * ({@code retry}), seguir sem os valores ({@code skip}), concluir com os
 * valores ({@code confirm}), reabrir com outro responsável
 * ({@code reassign}) ou registrar o efeito incerto como falha
 * ({@code fail}); a saída escolhida ({@code exit}, uma das
 * {@code choices} do incidente), os valores pelo id do campo, o responsável
 * da reatribuição, a observação e, no {@code confirm}, a exceção
 * ({@code override}) à conferência por API, que pede também
 * {@code executions:override-check} (ADR 0054).
 *
 * <p>
 * NOTE: cada valor é texto, número, booleano, nulo, uma lista de até
 * {@link TaskForm#MAX_LIST_ITEMS} textos e números ou, no grupo, até
 * {@link StepField#MAX_ROWS} linhas, cada uma um objeto com texto, número ou
 * booleano pelo id do subcampo (ADR 0041), como na decisão do {@code task};
 * o que depende da etapa (o campo obrigatório, o tipo de cada valor) é do
 * interpretador, no worker.
 */
public record ResolutionBody(
    @NotNull @Pattern(regexp = "retry|skip|confirm|reassign|fail") @Schema(
        enumeration = {
            "retry", "skip", "confirm",
            "reassign", "fail"}) String kind,
    @Schema(nullable = true) @Size(min = 1, max = 200) String exit,
    @Schema(nullable = true) Map<String, FieldValue> values,
    @Schema(nullable = true) @Valid ResolutionAssignee assignee,
    @Schema(nullable = true) @Size(max = 500) String note,
    @Schema(nullable = true) @Valid CheckOverrideBody override) {

  public record CheckOverrideBody(
      @NotNull @Size(min = CheckOverride.MIN_JUSTIFICATION,
          max = CheckOverride.MAX_JUSTIFICATION) String justification) {
  }

  ResolutionRequest toRequest() {
    ResolutionKind resolution = ResolutionKind.fromValue(kind).orElseThrow();
    return new ResolutionRequest(resolution, Optional.ofNullable(exit),
        FieldValues.of(values),
        assignee == null ? Optional.empty() : assignee.toAssignee(),
        Optional.ofNullable(note),
        Optional.ofNullable(override)
            .map(CheckOverrideBody::justification));
  }
}
