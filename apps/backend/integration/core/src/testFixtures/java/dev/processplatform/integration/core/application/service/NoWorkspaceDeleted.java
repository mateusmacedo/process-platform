package dev.processplatform.integration.core.application.service;

/** A conferência de workspace para o cenário em que nenhum foi excluído. */
public final class NoWorkspaceDeleted {

  private NoWorkspaceDeleted() {
  }

  public static DeletedWorkspaces check() {
    return new DeletedWorkspaces(new InMemoryWorkspaceClosures(),
        new StubWorkspaceStatus());
  }
}
