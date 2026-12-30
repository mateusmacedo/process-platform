package dev.processplatform.assistance.core.domain.model;

/**
 * Uma sugestão que mudou, sem conteúdo nenhum: quem a pediu, a intenção e a
 * revisão, que cresce a cada gravação visível.
 */
public record SuggestionChange(SuggestionId id, PersonId person,
    SuggestionIntent intent, long revision) {

  /** A própria pessoa, ou quem pode ler as sugestões de outras. */
  public boolean isVisibleTo(WorkspaceGrants granted) {
    return granted.holds(intent.permission())
        && (person.equals(granted.person())
            || granted.holds(AssistancePermission.READ_SUGGESTIONS));
  }
}
