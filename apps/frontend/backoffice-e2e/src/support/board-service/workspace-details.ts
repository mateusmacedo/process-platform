import type { Page } from '@playwright/test';

import type { BoardWorld } from './world';

export interface WorkspaceDetailsParams {
  readonly page: Page;
  readonly world: BoardWorld;
  readonly workspaceName: string;
}

/**
 * WHY: o quadro lê as pessoas do workspace ativo pelo `access` (`GET /access/workspaces/{id}`, pelo BFF) para o
 * responsável, as iniciais no card e o autor do comentário, e as tarefas leem os papéis para mostrar o nome do papel
 * responsável. Só esse caminho é respondido aqui, com os papéis, o diretório e os membros do momento da leitura; o spec
 * que simula o `access` registra as próprias rotas depois, e elas valem sobre esta.
 */
export async function installWorkspaceDetails({
  page,
  world,
  workspaceName,
}: WorkspaceDetailsParams): Promise<void> {
  const path = `/access/workspaces/${world.workspaceId}`;
  await page.route(
    (url) => url.pathname === path,
    async (route) => {
      if (route.request().method() !== 'GET') {
        await route.fallback();
        return;
      }
      await route.fulfill({
        status: 200,
        json: {
          id: world.workspaceId,
          name: workspaceName,
          permissions: [],
          revision: 1,
          roles: world.roles.map((role) => ({ ...role, revision: 1 })),
          groups: world.groups.map((group) => ({ ...group, revision: 1 })),
          members: world.members.map((member) => ({
            ...member,
            revision: 1,
            groups: world.groupsOf(member.personId),
            attributes: {},
          })),
        },
      });
    },
  );
}
