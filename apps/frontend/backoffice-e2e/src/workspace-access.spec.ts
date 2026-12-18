import { expect, type Page } from '@playwright/test';

import { card, cardTitles, openBoard } from './support/board-screen';
import { boardOf, E2E_PERSON } from './support/board-service/baseline';
import type { BoardWorld } from './support/board-service/world';
import {
  type BffSessionBody,
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';

const SECOND_WORKSPACE = { id: 'ws-e2e-2', name: 'Segundo espaço do e2e' };
const SECOND_BOARD_ID = 'board-second';
const SECOND_LANE = 'Fila do segundo espaço';
const SECOND_CARD = 'Pedido do segundo espaço';
const MAIN_TODO = ['Item 1', 'Item 2', 'Item 3'];
const ACTIVE_WORKSPACE_STORAGE_KEY = 'backoffice-workspace';
const WORKSPACE_IN_API_PATH = /^\/panel-api\/v1\/workspaces\/([^/]+)\//;

/**
 * A pessoa participa dos dois espaços com papéis diferentes: no do e2e, lê e edita quadros e processos; no segundo, só
 * lê quadros. Não administra a plataforma, então o menu segue só as permissões do workspace ativo.
 */
const IN_TWO_WORKSPACES: BffSessionBody = {
  user: { displayName: E2E_PERSON.name, personId: E2E_PERSON.personId },
  platformAdmin: false,
  workspaces: [
    {
      ...E2E_WORKSPACE,
      permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
    },
    { ...SECOND_WORKSPACE, permissions: ['boards:read'] },
  ],
};

/** A pessoa participa só do espaço do e2e, onde lê e edita quadros. */
const ONLY_IN_E2E_WORKSPACE = memberSession({
  person: E2E_PERSON,
  permissions: BOARD_PERMISSIONS,
});

function seedSecondWorkspaceBoard(board: BoardWorld): void {
  board.seedBoard({
    ...boardOf({
      id: SECOND_BOARD_ID,
      name: 'Quadro do segundo espaço',
      lanes: [{ id: 'second-queue', name: SECOND_LANE, cards: [SECOND_CARD] }],
    }),
    workspaceId: SECOND_WORKSPACE.id,
  });
}

interface DirectoryAnswer {
  readonly page: Page;
  readonly board: BoardWorld;
  /** A pessoa ainda participa do segundo espaço; sem isso, o `access` recusa a leitura das pessoas dele. */
  readonly participates: boolean;
}

/**
 * WHY: o quadro lê as pessoas do workspace ativo pelo `access` (`GET /access/workspaces/{id}`), e a fixture só responde
 * o do e2e; as rotas `/access/*` que a tela usa são simuladas no próprio spec.
 */
async function answerSecondWorkspaceDirectory({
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
          roles: [],
          members: board.members,
        },
      });
    },
  );
}

/** A lista dos espaços de quem não administra a plataforma: só o do e2e. */
async function answerWorkspaceList(page: Page): Promise<void> {
  await page.route(
    (url) => url.pathname === '/access/workspaces',
    (route) =>
      route.fulfill({
        json: { items: [{ ...E2E_WORKSPACE, permissions: [] }] },
      }),
  );
}

/** Os workspaces de cada chamada da página à API dos serviços, na ordem. */
function workspacesCalled(page: Page): string[] {
  const workspaces: string[] = [];
  page.on('request', (request) => {
    const found = WORKSPACE_IN_API_PATH.exec(new URL(request.url()).pathname);
    if (found !== null) {
      workspaces.push(found[1]);
    }
  });
  return workspaces;
}

interface WorkspaceSwitch {
  readonly page: Page;
  readonly from: string;
  readonly to: string;
}

/**
 * Troca o workspace ativo pelo seletor do cabeçalho.
 *
 * WHY: o clique que chega antes da hidratação se perde; repete a abertura do seletor até a opção aparecer.
 */
async function switchWorkspace({ page, from, to }: WorkspaceSwitch) {
  const toggle = page.getByRole('button', {
    name: `Espaço de trabalho: ${from}`,
  });
  const option = page.getByRole('button', { name: to, exact: true });
  await expect(async () => {
    if (!(await option.isVisible())) {
      await toggle.click();
    }
    await expect(option).toBeVisible({ timeout: 1000 });
  }).toPass();
  await option.click();
  await expect(
    page.getByRole('button', { name: `Espaço de trabalho: ${to}` }),
  ).toBeVisible();
}

test.describe('acesso entre espaços de trabalho', () => {
  test('a pessoa troca de espaço e passa a ver o quadro, o menu e o canal do outro', async ({
    page,
    board,
    signIn,
    realtime,
  }) => {
    seedSecondWorkspaceBoard(board);
    await answerSecondWorkspaceDirectory({ page, board, participates: true });
    await signIn(IN_TWO_WORKSPACES);
    await openBoard(page);
    await expect(cardTitles(page, 'A fazer')).toHaveText(MAIN_TODO);
    await expect(menuLink(page, 'Processos')).toBeVisible();
    await realtime.waitUntilWatching('board:board-1');

    await switchWorkspace({
      page,
      from: E2E_WORKSPACE.name,
      to: SECOND_WORKSPACE.name,
    });

    await expect(cardTitles(page, SECOND_LANE)).toHaveText([SECOND_CARD]);
    await expect(card(page, 'Item 1')).toHaveCount(0);
    await expect(menuLink(page, 'Quadro', true)).toBeVisible();
    await expect(menuLink(page, 'Processos')).toHaveCount(0);
    await realtime.waitUntilWatching(
      `board:${SECOND_BOARD_ID}`,
      SECOND_WORKSPACE.id,
    );
  });

  test('no espaço em que só lê quadros, a rota do Editor leva para a página sem acesso', async ({
    page,
    board,
    signIn,
  }) => {
    seedSecondWorkspaceBoard(board);
    await answerSecondWorkspaceDirectory({ page, board, participates: true });
    await signIn(IN_TWO_WORKSPACES);
    await openBoard(page);
    await switchWorkspace({
      page,
      from: E2E_WORKSPACE.name,
      to: SECOND_WORKSPACE.name,
    });
    await expect(cardTitles(page, SECOND_LANE)).toHaveText([SECOND_CARD]);

    await page.goto('/processos');

    await expect(page).toHaveURL(/\/sem-acesso/);
    await expect(
      page.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
    await expect(menuLink(page, 'Processos')).toHaveCount(0);
    await expect(menuLink(page, 'Quadro')).toBeVisible();
  });

  test('sem permissão nenhuma, a pessoa vê e abre só Início e Espaços de trabalho', async ({
    page,
    signIn,
  }) => {
    await answerWorkspaceList(page);
    await signIn(memberSession({ person: E2E_PERSON, permissions: [] }));

    await page.goto('/');

    await expect(
      page.getByRole('heading', { level: 1, name: 'Início' }),
    ).toBeVisible();
    await expect(menuLink(page, 'Início')).toBeVisible();
    await expect(menuLink(page, 'Quadro')).toHaveCount(0);
    await expect(menuLink(page, 'Processos')).toHaveCount(0);
    await openMenuGroup(page, 'Administração');
    await expect(menuLink(page, 'Conexões')).toHaveCount(0);
    await openByMenu({
      page,
      group: 'Administração',
      item: 'Espaços de trabalho',
    });
    await expect(page).toHaveURL(/\/administracao\/espacos$/);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Espaços de trabalho' }),
    ).toBeVisible();
  });

  test('quem não participa do outro espaço não o vê nem abre o quadro dele pelo endereço', async ({
    page,
    board,
    signIn,
    realtime,
  }) => {
    seedSecondWorkspaceBoard(board);
    const workspaces = workspacesCalled(page);
    await page.addInitScript(
      `localStorage.setItem('${ACTIVE_WORKSPACE_STORAGE_KEY}', '${SECOND_WORKSPACE.id}')`,
    );
    await signIn(ONLY_IN_E2E_WORKSPACE);

    await openBoard(page, `/quadro?quadro=${SECOND_BOARD_ID}`);

    await expect(cardTitles(page, 'A fazer')).toHaveText(MAIN_TODO);
    await expect(page).toHaveURL(/[?&]quadro=board-1(&|$)/);
    await expect(card(page, SECOND_CARD)).toHaveCount(0);
    await expect(page.getByText(SECOND_WORKSPACE.name)).toHaveCount(0);
    await realtime.waitUntilWatching('board:board-1');
    expect(workspaces).toContain(E2E_WORKSPACE.id);
    expect(workspaces).not.toContain(SECOND_WORKSPACE.id);
    const streamWorkspaces = realtime
      .connections()
      .map((connection) => connection.workspaceId);
    expect(streamWorkspaces).not.toContain(SECOND_WORKSPACE.id);
  });

  test('quem saiu do outro espaço depois de entrar recebe a recusa do serviço e não vê o quadro dele', async ({
    page,
    board,
    signIn,
    grants,
  }) => {
    seedSecondWorkspaceBoard(board);
    await answerSecondWorkspaceDirectory({ page, board, participates: false });
    await signIn(IN_TWO_WORKSPACES);
    grants.revoke({
      personId: E2E_PERSON.personId,
      workspaceId: SECOND_WORKSPACE.id,
    });
    await openBoard(page);

    await switchWorkspace({
      page,
      from: E2E_WORKSPACE.name,
      to: SECOND_WORKSPACE.name,
    });

    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar os quadros.' });
    await expect(failure).toContainText(
      'Você não tem permissão para fazer isso neste espaço.',
    );
    await expect(card(page, SECOND_CARD)).toHaveCount(0);
    await expect(card(page, 'Item 1')).toHaveCount(0);
  });
});
