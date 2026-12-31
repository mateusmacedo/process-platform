package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * As fontes do preenchimento, tiradas da tarefa, dos dados do processo e do
 * cartão, nessa ordem.
 *
 * <p>
 * INVARIANT: o identificador da fonte é a posição dela, e nunca deriva da
 * tarefa nem do cartão.
 */
public final class FillSources {

  private final List<FillSource> sources = new ArrayList<>();

  private FillSources() {
  }

  public static List<FillSource> of(FillTask task, FillTask.Field asked,
      Optional<FillCard> card) {
    FillSources collected = new FillSources();
    collected.addTask(task, asked);
    collected.addProcessData(task.processData());
    card.ifPresent(collected::addCard);
    return List.copyOf(collected.sources);
  }

  private void addTask(FillTask task, FillTask.Field asked) {
    add(FillSource.Kind.TASK, "Etapa", task.stepName());
    add(FillSource.Kind.TASK, "Campo a preencher", asked.label());
    task.instructions()
        .ifPresent(text -> add(FillSource.Kind.TASK, "Instruções", text));
    task.expectedResult().ifPresent(
        text -> add(FillSource.Kind.TASK, "Resultado esperado", text));
    task.description().ifPresent(
        text -> add(FillSource.Kind.TASK, "Descrição da tarefa", text));
  }

  private void addProcessData(List<LabelledValue> values) {
    values.forEach(
        value -> add(FillSource.Kind.PROCESS, value.label(), value.value()));
  }

  private void addCard(FillCard card) {
    add(FillSource.Kind.CARD, "Título do cartão", card.title());
    card.description().ifPresent(
        text -> add(FillSource.Kind.CARD, "Descrição do cartão", text));
    card.fields().forEach(
        field -> add(FillSource.Kind.CARD, field.label(), field.value()));
  }

  private void add(FillSource.Kind kind, String label, String text) {
    if (!text.isBlank()) {
      sources.add(
          new FillSource("s" + (sources.size() + 1), kind, label, text));
    }
  }
}
