import type { Page } from '@playwright/test';

import type { BoardWorld } from './board-service/world';
import { SECOND_WORKSPACE } from './workspaces';

export interface DirectoryAnswer {
  readonly page: Page;
  readonly board: BoardWorld;
  /** A pessoa ainda participa do segundo espaço; sem isso, o `access` recusa a leitura das pessoas dele. */
  readonly participates: boolean;
}

/**
 * WHY: o quadro lê as pessoas do workspace ativo pelo `access` (`GET /access/workspaces/{id}`), e a fixture só responde
 * o do e2e; as rotas `/access/*` que a tela usa são simuladas à parte.
 */
export async function answerSecondWorkspaceDirectory({
  page,
  board,
  participates,
}: DirectoryAnswer): Promise<void> {
  const path = `/access/workspaces/${SECOND_WORKSPACE.id}`;
  await page.route(
    (url) => url.pathname === path,
    (route) => {
      if (!participates) {
        return route.fulfill({
          status: 403,
          json: {
            error: {
              code: 'forbidden',
              message: 'Você não participa deste espaço de trabalho.',
              requestId: 'e2e',
            },
          },
        });
      }
      return route.fulfill({
        json: {
          ...SECOND_WORKSPACE,
          permissions: [],
          revision: 1,
          roles: [],
          members: board.members.map((member) => ({
            ...member,
            revision: 1,
          })),
        },
      });
    },
  );
}
