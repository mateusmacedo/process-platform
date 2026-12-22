package dev.processplatform.board.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Automation.Definition;

/**
 * Um modelo pré-definido de automação, que a pessoa copia para o quadro. É só
 * definição: não executa nada e não grava nada.
 */
public record AutomationTemplate(String key, String description,
    Definition definition) {

  public AutomationTemplate {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(definition, "definition");
  }

  /** Os modelos que substituem as reações fixas de hoje (ADR 0047). */
  public static List<AutomationTemplate> catalog() {
    return List.of(
        new AutomationTemplate("parentFollowsChildren",
            "O cartão pai vai para a coluna de conclusão quando todos os filhos "
                + "já estão lá.",
            new Definition("Pai acompanha os filhos", true,
                new AutomationTrigger.Event("card.moved", 1),
                Optional.of("entrada.cartao.pai != \"\""
                    + " && entrada.cartao.irmaos.total > 0"
                    + " && entrada.cartao.irmaos.total =="
                    + " entrada.cartao.irmaos.concluidos"),
                List.of(new AutomationAction.MoveCard(
                    AutomationAction.CardSubject.PARENT_OF_EVENT_CARD,
                    new AutomationAction.ColumnTarget.Done())))),
        new AutomationTemplate("parentFollowsArchivedChildren",
            "O cartão pai vai para a coluna de conclusão quando o último filho"
                + " pendente é arquivado.",
            new Definition("Pai segue os filhos arquivados", true,
                new AutomationTrigger.Event("card.archived", 1),
                Optional.of("entrada.cartao.pai != \"\""
                    + " && entrada.cartao.irmaos.total > 0"
                    + " && entrada.cartao.irmaos.total =="
                    + " entrada.cartao.irmaos.concluidos"),
                List.of(new AutomationAction.MoveCard(
                    AutomationAction.CardSubject.PARENT_OF_EVENT_CARD,
                    new AutomationAction.ColumnTarget.Done())))),
        new AutomationTemplate("processEndMovesCard",
            "O cartão vai para a coluna de conclusão quando o processo termina "
                + "por conclusão.",
            new Definition("Fim do processo move o cartão", true,
                new AutomationTrigger.Event("run.closed", 1),
                Optional.of("entrada.evento.causa == \"completed\""),
                List.of(new AutomationAction.MoveCard(
                    AutomationAction.CardSubject.EVENT_CARD,
                    new AutomationAction.ColumnTarget.Done())))),
        new AutomationTemplate("childInherits",
            "O filho recebe o responsável e as etiquetas do pai ao ser criado.",
            new Definition("Filho herda do pai", true,
                new AutomationTrigger.Event("card.created", 1),
                Optional.of("entrada.cartao.pai != \"\""),
                List.of(
                    new AutomationAction.AssignCard(
                        AutomationAction.CardSubject.EVENT_CARD,
                        new AutomationAction.PersonSource.ParentAssignee()),
                    new AutomationAction.AddLabel(
                        AutomationAction.CardSubject.EVENT_CARD,
                        new AutomationAction.LabelSource.ParentLabels())))));
  }

  public static Optional<AutomationTemplate> find(String key) {
    return catalog().stream().filter(template -> template.key().equals(key))
        .findFirst();
  }
}
