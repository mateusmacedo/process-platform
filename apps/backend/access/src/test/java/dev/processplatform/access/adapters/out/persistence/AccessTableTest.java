package dev.processplatform.access.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class AccessTableTest {

  private static Workspace workspace(String id, String name) {
    return new Workspace(new WorkspaceId(id), name);
  }

  @Test
  void buildsTheIndexKeyFromTheNormalizedNameAndTheId() {
    assertEquals("NAME#jurídico#w-1",
        AccessTable.workspaceByName(workspace("w-1", " Jurídico ")));
  }

  /**
   * NOTE: divergência que já existia: no índice, um nome seguido de um
   * caractere abaixo do separador {@code #} (o espaço, por exemplo) sai antes
   * do nome que é prefixo dele; o comparador do domínio põe o prefixo antes.
   * Mudar a chave pede migração dos dados gravados.
   */
  @Test
  void theIndexKeyPutsAPrefixNameAfterALongerOneThatContinuesWithASpace() {
    Workspace prefix = workspace("w-1", "ab");
    Workspace longer = workspace("w-2", "ab c");

    assertTrue(Workspace.BY_NAME.compare(prefix, longer) < 0);
    assertTrue(AccessTable.workspaceByName(prefix)
        .compareTo(AccessTable.workspaceByName(longer)) > 0);
  }
}
