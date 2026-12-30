import { expect, type Page } from '@playwright/test';

import { card, cardTitles, openBoard } from './support/board-screen';
import { boardOf, E2E_PERSON } from './support/board-service/baseline';
import { installBoardService } from './support/board-service/fake-board-service';
import { installWorkspaceDetails } from './support/board-service/workspace-details';
import type { BoardWorld } from './support/board-service/world';
import { tabTo } from './support/process-collaboration-screen';
import { contrastOf } from './support/process-diagram-lines';
import {
  draftStatus,
  nodes,
  openEditor,
} from './support/process-editor-screen';
import { installRealtimeChannel } from './support/realtime/realtime-channel';
import { answerSecondWorkspaceDirectory } from './support/second-workspace-directory';
import {
  type BffSessionBody,
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  PROCESS_PERMISSIONS,
  SIGNED_IN_ADMIN,
  test,
} from './support/session-test';
import {
  expectActiveWorkspace,
  inWorkspace,
  openWorkspaceDialog,
  SECOND_WORKSPACE,
  switchWorkspace,
  withSecondWorkspace,
  workspacesCalled,
} from './support/workspaces';

const SECOND_BOARD_ID = 'board-second';
const SECOND_LANE = 'Fila do segundo espaço';
const SECOND_CARD = 'Pedido do segundo espaço';
const UNKNOWN_WORKSPACE_ID = 'ws-sem-acesso';
const REFUSAL_TITLE = 'Você não tem acesso a este espaço de trabalho';
const NEW_BLOCK = 'Inserir Temporizador';
const UNSAVED = 'Alterações não salvas';

/**
 * WHY: recarregar antes de o painel levar o processo ao endereço faz o voltar abrir um documento novo, e aí quem
 * pergunta é o navegador, e não o painel.
 */
const EDITOR_IN_FIRST_WORKSPACE = /[?&]espaco=ws-e2e&processo=process-1$/;

const TAB_WORKSPACE_KEY = 'backoffice-workspace';
const MANY_WORKSPACES = 60;
/** O contraste mínimo do WCAG 2 (AA) para texto pequeno. */
const MIN_TEXT_CONTRAST = 4.5;

const IN_TWO_WORKSPACES = withSecondWorkspace(
  memberSession({
    person: E2E_PERSON,
    permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
  }),
  [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
);

const ADMIN_OF_MANY: BffSessionBody = {
  ...SIGNED_IN_ADMIN,
  workspaces: [
    ...SIGNED_IN_ADMIN.workspaces,
    ...Array.from({ length: MANY_WORKSPACES }, (_, index) => ({
      id: `ws-${index + 1}`,
      name: `Núcleo ${String(index + 1).padStart(2, '0')}`,
      permissions: [],
    })),
  ],
};

interface TwoWorkspaces {
  readonly page: Page;
  readonly board: BoardWorld;
  readonly signIn: (body: BffSessionBody) => Promise<void>;
}

async function enterTwoWorkspaces({
  page,
  board,
  signIn,
}: TwoWorkspaces): Promise<void> {
  board.seedBoard({
    ...boardOf({
      id: SECOND_BOARD_ID,
      name: 'Quadro do segundo espaço',
      lanes: [{ id: 'second-queue', name: SECOND_LANE, cards: [SECOND_CARD] }],
    }),
    workspaceId: SECOND_WORKSPACE.id,
  });
  await answerSecondWorkspaceDirectory({ page, board, participates: true });
  await signIn(IN_TWO_WORKSPACES);
}

/**
 * Outra aba do mesmo navegador, com o BFF e o `board` simulados sobre o mesmo estado.
 *
 * WHY: as rotas dos falsos são da página, e não do contexto; só o cookie de sessão vale para as duas.
 */
async function openOtherTab(page: Page, board: BoardWorld): Promise<Page> {
  const tab = await page.context().newPage();
  await tab.route('**/auth/session', (route) =>
    route.fulfill({ json: IN_TWO_WORKSPACES }),
  );
  await installWorkspaceDetails({
    page: tab,
    world: board,
    workspaceName: E2E_WORKSPACE.name,
  });
  await answerSecondWorkspaceDirectory({
    page: tab,
    board,
    participates: true,
  });
  await installBoardService({ page: tab, world: board, admits: () => true });
  await installRealtimeChannel({
    page: tab,
    workspaceId: E2E_WORKSPACE.id,
    signedIn: () => true,
  });
  return tab;
}

async function insertUnsavedBlock(page: Page): Promise<void> {
  await expect(nodes(page)).toHaveCount(3);
  const library = page.getByRole('region', { name: 'Blocos' });
  await library.getByRole('searchbox', { name: 'Buscar bloco' }).fill('timer');
  await library.getByRole('button', { name: NEW_BLOCK }).click();
  await expect(nodes(page)).toHaveCount(4);
  await expect(draftStatus(page)).toContainText(UNSAVED);
}

async function makeUnsavedDraft(page: Page): Promise<void> {
  await openEditor(page);
  await insertUnsavedBlock(page);
}

/**
 * WHY: o `history.back` na página, e não o `goBack` do Playwright, porque o painel desfaz a travessia segurada e a
 * navegação que o Playwright esperaria não se completa.
 */
async function goBack(page: Page): Promise<void> {
  await page.evaluate('history.back()');
}

async function goForward(page: Page): Promise<void> {
  await page.evaluate('history.forward()');
}

async function chooseSecondWithUnsaved(page: Page) {
  const dialog = await openWorkspaceDialog(page);
  await dialog
    .getByRole('button', { name: new RegExp(`^${SECOND_WORKSPACE.name}`) })
    .click();
  const question = page.getByRole('dialog', { name: UNSAVED });
  await expect(question).toBeVisible();
  return question;
}

test.describe('espaço de trabalho ativo', () => {
  test('troca pelo menu só com o teclado', async ({ page, board, signIn }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    await openBoard(page);
    const menu = page.getByRole('button', { name: 'Abrir o menu do usuário' });

    await tabTo({ page, control: menu });
    await page.keyboard.press('Enter');
    await tabTo({
      page,
      control: page.getByRole('button', { name: 'Trocar de espaço' }),
    });
    await page.keyboard.press('Enter');
    await expect(
      page.getByRole('searchbox', { name: 'Buscar espaço de trabalho' }),
    ).toBeFocused();
    await page.keyboard.type('segundo');
    await tabTo({
      page,
      control: page
        .getByRole('list', { name: 'Espaços de trabalho' })
        .getByRole('button', { name: SECOND_WORKSPACE.name }),
    });
    await page.keyboard.press('Enter');

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    await expect(cardTitles(page, SECOND_LANE)).toHaveText([SECOND_CARD]);
    await expect(page).toHaveURL(/[?&]espaco=ws-e2e-2(&|$)/);
    await expect(page).not.toHaveURL(/quadro=board-1(&|$)/);
  });

  test('o link de outro espaço abre o quadro dele, sem pedir o do anterior', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const workspaces = workspacesCalled(page);

    await openBoard(
      page,
      inWorkspace(`/quadro?quadro=${SECOND_BOARD_ID}`, SECOND_WORKSPACE.id),
    );

    await expect(cardTitles(page, SECOND_LANE)).toHaveText([SECOND_CARD]);
    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    expect(workspaces).not.toContain(E2E_WORKSPACE.id);
  });

  test('o link de um espaço sem acesso é recusado, e a pessoa escolhe outro', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const workspaces = workspacesCalled(page);

    await page.goto(inWorkspace('/quadro', UNKNOWN_WORKSPACE_ID));
    await expect(
      page.getByRole('heading', { name: REFUSAL_TITLE }),
    ).toBeVisible();
    expect(workspaces).not.toContain(UNKNOWN_WORKSPACE_ID);
    await page.getByRole('button', { name: 'Escolher outro espaço' }).click();
    await page
      .getByRole('dialog', { name: 'Trocar de espaço' })
      .getByRole('button', { name: new RegExp(`^${SECOND_WORKSPACE.name}`) })
      .click();

    await expect(cardTitles(page, SECOND_LANE)).toHaveText([SECOND_CARD]);
    expect(workspaces).not.toContain(UNKNOWN_WORKSPACE_ID);
  });

  test('duas abas continuam cada uma no seu espaço depois de recarregar', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    await openBoard(page);
    const other = await openOtherTab(page, board);
    await openBoard(other);
    await switchWorkspace(other, SECOND_WORKSPACE.name);

    await page.reload();
    await other.reload();
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);
    await expectActiveWorkspace(other, SECOND_WORKSPACE.name);

    await openBoard(page);
    await openBoard(other);

    await expect(card(page, 'Item 1')).toBeVisible();
    await expect(cardTitles(other, SECOND_LANE)).toHaveText([SECOND_CARD]);
    await expect(page).toHaveURL(/[?&]espaco=ws-e2e(&|$)/);
    await expect(other).toHaveURL(/[?&]espaco=ws-e2e-2(&|$)/);
  });

  test('com rascunho não salvo, cancelar fica e "Salvar e trocar" grava antes de trocar', async ({
    page,
    board,
    signIn,
    processes,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const saved = processes.draftText('process-1');
    await makeUnsavedDraft(page);

    const first = await chooseSecondWithUnsaved(page);
    await first.getByRole('button', { name: 'Cancelar' }).click();
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);
    await expect(nodes(page)).toHaveCount(4);

    const second = await chooseSecondWithUnsaved(page);
    await second.getByRole('button', { name: 'Salvar e trocar' }).click();

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    await expect(page).toHaveURL(/\/processos\?(.*&)?espaco=ws-e2e-2(&|$)/);
    await expect.poll(() => processes.draftText('process-1')).not.toBe(saved);
    expect(processes.draftText('process-1')).toContain('timer');
  });

  test('"Trocar sem salvar" descarta o rascunho', async ({
    page,
    board,
    signIn,
    processes,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const saved = processes.draftText('process-1');
    await makeUnsavedDraft(page);

    const question = await chooseSecondWithUnsaved(page);
    await question.getByRole('button', { name: 'Trocar sem salvar' }).click();

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    expect(processes.draftText('process-1')).toBe(saved);
  });

  test('sair do documento com rascunho pede confirmação ao navegador', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    await makeUnsavedDraft(page);
    const asked: string[] = [];
    page.on('dialog', async (dialog) => {
      asked.push(dialog.type());
      await dialog.dismiss();
    });

    await page.evaluate('location.reload()');

    await expect.poll(() => asked).toEqual(['beforeunload']);
    await expect(nodes(page)).toHaveCount(4);
  });

  test('o voltar do navegador pergunta antes de descartar o rascunho', async ({
    page,
    board,
    signIn,
    processes,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const saved = processes.draftText('process-1');
    await openEditor(page);
    await switchWorkspace(page, SECOND_WORKSPACE.name);
    await switchWorkspace(page, E2E_WORKSPACE.name);
    await expect(page).toHaveURL(EDITOR_IN_FIRST_WORKSPACE);
    await page.reload();
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);
    await insertUnsavedBlock(page);
    const question = page.getByRole('dialog', { name: UNSAVED });

    await goBack(page);
    await question.getByRole('button', { name: 'Cancelar' }).click();

    await expect(question).toHaveCount(0);
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);
    await expect(page).toHaveURL(/[?&]espaco=ws-e2e(&|$)/);
    await expect(nodes(page)).toHaveCount(4);

    await goBack(page);
    await question.getByRole('button', { name: 'Trocar sem salvar' }).click();

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    await expect(page).toHaveURL(/[?&]espaco=ws-e2e-2(&|$)/);
    expect(processes.draftText('process-1')).toBe(saved);
  });

  test('o avançar do navegador também pergunta, e "Salvar e trocar" grava', async ({
    page,
    board,
    signIn,
    processes,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const saved = processes.draftText('process-1');
    await openEditor(page);
    await switchWorkspace(page, SECOND_WORKSPACE.name);
    await goBack(page);
    await expectActiveWorkspace(page, E2E_WORKSPACE.name);
    await insertUnsavedBlock(page);

    await goForward(page);
    const question = page.getByRole('dialog', { name: UNSAVED });
    await question.getByRole('button', { name: 'Salvar e trocar' }).click();

    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    await expect.poll(() => processes.draftText('process-1')).not.toBe(saved);
    expect(processes.draftText('process-1')).toContain('timer');
  });

  test('a recusa não chama a API nem grava o espaço na aba', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const workspaces = workspacesCalled(page);
    const tabWorkspace = () =>
      page.evaluate((key) => sessionStorage.getItem(key), TAB_WORKSPACE_KEY);

    await page.goto(inWorkspace('/quadro', UNKNOWN_WORKSPACE_ID));
    await expect(
      page.getByRole('heading', { name: REFUSAL_TITLE }),
    ).toBeVisible();
    await page
      .getByRole('navigation', { name: 'Menu lateral' })
      .getByRole('link', { name: 'Início' })
      .click();

    await expect(page).not.toHaveURL(/espaco=/);
    await expect(page.getByRole('contentinfo')).toContainText(
      'Nenhum espaço de trabalho aberto',
    );
    expect(workspaces).toEqual([]);
    expect(await tabWorkspace()).toBeNull();
  });

  test('a recusa em aba com outro espaço guardado não o troca nem chama a API do alheio', async ({
    page,
    board,
    signIn,
  }) => {
    await enterTwoWorkspaces({ page, board, signIn });
    const tabWorkspace = () =>
      page.evaluate((key) => sessionStorage.getItem(key), TAB_WORKSPACE_KEY);
    await page.goto(inWorkspace('/quadro', SECOND_WORKSPACE.id));
    await expectActiveWorkspace(page, SECOND_WORKSPACE.name);
    const before = await tabWorkspace();
    const workspaces = workspacesCalled(page);

    await page.goto(inWorkspace('/quadro', UNKNOWN_WORKSPACE_ID));

    await expect(
      page.getByRole('heading', { name: REFUSAL_TITLE }),
    ).toBeVisible();
    expect(workspaces).not.toContain(UNKNOWN_WORKSPACE_ID);
    expect(before).not.toBeNull();
    expect(await tabWorkspace()).toBe(before);
  });

  test('quem administra a plataforma acha um espaço na lista longa pela busca', async ({
    page,
    signIn,
  }) => {
    await signIn(ADMIN_OF_MANY);
    await page.goto('/');
    const dialog = await openWorkspaceDialog(page);
    const options = dialog
      .getByRole('list', { name: 'Espaços de trabalho' })
      .getByRole('button');
    await expect(options).toHaveCount(MANY_WORKSPACES + 1);

    await dialog
      .getByRole('searchbox', { name: 'Buscar espaço de trabalho' })
      .fill('nucleo 37');
    await expect(options).toHaveText(['Núcleo 37']);
    await options.click();

    await expectActiveWorkspace(page, 'Núcleo 37');
    await expect(page).toHaveURL(inWorkspace('/', 'ws-37'));
  });
});

for (const theme of ['light', 'dark'] as const) {
  test.describe(`espaço de trabalho ativo no tema ${theme}`, () => {
    test.use({ colorScheme: theme });

    test('o diálogo, o rodapé e a recusa têm nomes e texto legível', async ({
      page,
      board,
      signIn,
    }) => {
      await enterTwoWorkspaces({ page, board, signIn });
      await page.goto('/');
      await expect(page.locator('html')).toHaveAttribute(
        'data-coreui-theme',
        theme,
      );
      const dialog = await openWorkspaceDialog(page);
      const current = dialog.getByRole('button', {
        name: new RegExp(`^${E2E_WORKSPACE.name}`),
      });

      await expect(current).toHaveAttribute('aria-current', 'true');
      for (const text of [
        current,
        current.getByText('Em uso'),
        page
          .getByRole('contentinfo')
          .getByText(`Espaço: ${E2E_WORKSPACE.name}`),
      ]) {
        expect(await contrastOf(text)).toBeGreaterThanOrEqual(
          MIN_TEXT_CONTRAST,
        );
      }
      await page.keyboard.press('Escape');
      await expect(dialog).toHaveCount(0);

      await page.goto(inWorkspace('/', UNKNOWN_WORKSPACE_ID));
      const refusal = page.getByRole('heading', { name: REFUSAL_TITLE });
      await expect(refusal).toBeVisible();
      expect(await contrastOf(refusal)).toBeGreaterThanOrEqual(
        MIN_TEXT_CONTRAST,
      );
    });
  });
}
