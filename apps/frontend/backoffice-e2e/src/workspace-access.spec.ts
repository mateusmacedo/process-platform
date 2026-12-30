import { expect, type Page } from '@playwright/test';

import { card, cardTitles, openBoard } from './support/board-screen';
import { boardOf, E2E_PERSON } from './support/board-service/baseline';
import type { BoardWorld } from './support/board-service/world';
import { answerSecondWorkspaceDirectory } from './support/second-workspace-directory';
import {
  type BffSessionBody,
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';
import {
  inWorkspace,
  SECOND_WORKSPACE,
  switchWorkspace,
  workspacesCalled,
} from './support/workspaces';

const SECOND_BOARD_ID = 'board-second';
const SECOND_LANE = 'Fila do segundo espaço';
const SECOND_CARD = 'Pedido do segundo espaço';
const MAIN_TODO = ['Item 1', 'Item 2', 'Item 3'];
const TAB_WORKSPACE_STORAGE_KEY = 'backoffice-workspace';
const TAB_OWNER_STORAGE_KEY = 'backoffice-workspace-person';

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

    await switchWorkspace(page, SECOND_WORKSPACE.name);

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
    await switchWorkspace(page, SECOND_WORKSPACE.name);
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
    await expect(page).toHaveURL(inWorkspace('/administracao/espacos'));
    await expect(
      page.getByRole('heading', { level: 1, name: 'Espaços de trabalho' }),
    ).toBeVisible();
  });

  test('o espaço guardado na aba que a pessoa não alcança é avisado, e o quadro dele não abre', async ({
    page,
    board,
    signIn,
    realtime,
  }) => {
    seedSecondWorkspaceBoard(board);
    const workspaces = workspacesCalled(page);
    await page.addInitScript(
      `sessionStorage.setItem('${TAB_WORKSPACE_STORAGE_KEY}', '${SECOND_WORKSPACE.id}');
       sessionStorage.setItem('${TAB_OWNER_STORAGE_KEY}', '${E2E_PERSON.personId}')`,
    );
    await signIn(ONLY_IN_E2E_WORKSPACE);

    await openBoard(page, `/quadro?quadro=${SECOND_BOARD_ID}`);

    await expect(cardTitles(page, 'A fazer')).toHaveText(MAIN_TODO);
    await expect(page).toHaveURL(/[?&]quadro=board-1(&|$)/);
    await expect(page).toHaveURL(/[?&]espaco=ws-e2e(&|$)/);
    await expect(
      page.getByRole('alert').filter({
        hasText: `O espaço de trabalho que você usava não está mais disponível. Você está em ${E2E_WORKSPACE.name}.`,
      }),
    ).toBeVisible();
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

    await switchWorkspace(page, SECOND_WORKSPACE.name);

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
