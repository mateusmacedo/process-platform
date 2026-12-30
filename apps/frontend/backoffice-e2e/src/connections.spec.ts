import { expect } from '@playwright/test';
import {
  ERP_CONNECTION,
  ERP_SECRET,
  NOTICES_CONNECTION,
} from './support/connection-seeds';
import {
  CONNECTIONS_ADDRESS,
  fillForm,
  openConnections,
  openCreation,
  rowCells,
} from './support/connections-screen';
import {
  BOARD_PERMISSIONS,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const EMPTY_TEXT = 'Nenhuma conexão neste espaço.';
const NEW_SECRET = 'Bearer s3gr3d0-novo';

/** Quem desenha processos e lê o quadro, sem administrar o espaço (`workspace:manage`) nem a plataforma. */
const DESIGNER = memberSession({
  person: { personId: 'person-bruno', name: 'Bruno Lima' },
  permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
});

test.describe('Conexões', () => {
  test('sem conexão no espaço, a tela aberta pelo menu mostra o estado vazio', async ({
    page,
  }) => {
    await page.goto('/');

    await openByMenu({ page, group: 'Administração', item: 'Conexões' });

    await expect(page).toHaveURL(inWorkspace(CONNECTIONS_ADDRESS));
    await expect(page.getByText(EMPTY_TEXT)).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Nova conexão' }),
    ).toBeVisible();
  });

  test('cria a conexão HTTP com segredo, que vai ao cofre e nunca volta à tela', async ({
    page,
    processes,
  }) => {
    await openConnections(page);
    const dialog = await openCreation(page);

    await fillForm(dialog, {
      Nome: 'ERP',
      'URL de destino': 'https://erp.exemplo.com',
      Capacidade: '3',
      'Cabeçalho de idempotência': 'Idempotency-Key',
      'Cabeçalho do segredo': 'Authorization',
      Segredo: ERP_SECRET,
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    await expect(page.getByText('Conexão "ERP" criada.')).toBeVisible();
    await expect(rowCells(page, 'ERP')).toHaveText([
      'ERP',
      'HTTP',
      'https://erp.exemplo.com',
      '3',
      '60',
      'Não se aplica',
      'Configurado',
      /Editar/,
    ]);
    const created = processes.connections.byName('ERP');
    expect(created).toMatchObject({
      type: 'http',
      capacity: 3,
      ratePerMinute: 60,
      allowedRecipientDomains: [],
      idempotencyHeader: 'Idempotency-Key',
      authHeader: 'Authorization',
      secretConfigured: true,
    });
    expect(created).not.toHaveProperty('secret');
    expect(processes.connections.secretOf(created?.connectionId ?? '')).toBe(
      ERP_SECRET,
    );
    await expect(page.getByText(ERP_SECRET)).toHaveCount(0);

    await page.getByRole('button', { name: 'Editar a conexão ERP' }).click();
    const edition = page.getByRole('dialog', { name: 'Editar conexão' });
    await expect(edition.getByLabel('Segredo', { exact: true })).toHaveValue(
      '',
    );
  });

  test('edita a capacidade sem trocar o segredo guardado', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openConnections(page);

    await page.getByRole('button', { name: 'Editar a conexão ERP' }).click();
    const dialog = page.getByRole('dialog', { name: 'Editar conexão' });
    await expect(dialog.getByLabel('Segredo', { exact: true })).toHaveValue('');
    await fillForm(dialog, { Capacidade: '8' });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Conexão "ERP" atualizada.')).toBeVisible();
    await expect(rowCells(page, 'ERP').nth(3)).toHaveText('8');
    const saved = processes.connections.find(ERP_CONNECTION.connectionId);
    expect(saved).toMatchObject({
      capacity: 8,
      revision: 2,
      secretConfigured: true,
      authHeader: 'Authorization',
    });
    expect(processes.connections.secretOf(ERP_CONNECTION.connectionId)).toBe(
      ERP_SECRET,
    );
  });

  test('troca o segredo digitando um valor novo', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openConnections(page);

    await page.getByRole('button', { name: 'Editar a conexão ERP' }).click();
    const dialog = page.getByRole('dialog', { name: 'Editar conexão' });
    await fillForm(dialog, { Segredo: NEW_SECRET });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Conexão "ERP" atualizada.')).toBeVisible();
    await expect
      .poll(() => processes.connections.secretOf(ERP_CONNECTION.connectionId))
      .toBe(NEW_SECRET);
    await expect(page.getByText(NEW_SECRET)).toHaveCount(0);
  });

  test('remove a conexão confirmada na janela', async ({ page, processes }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openConnections(page);

    await page.getByRole('button', { name: 'Remover a conexão ERP' }).click();
    const dialog = page.getByRole('dialog', { name: 'Remover conexão' });
    await dialog.getByRole('button', { name: 'Remover' }).click();

    await expect(page.getByText('Conexão "ERP" removida.')).toBeVisible();
    await expect(page.getByText(EMPTY_TEXT)).toBeVisible();
    expect(
      processes.connections.find(ERP_CONNECTION.connectionId),
    ).toBeUndefined();
    expect(
      processes.connections.secretOf(ERP_CONNECTION.connectionId),
    ).toBeUndefined();
  });

  test('a conexão usada por uma versão publicada não sai, e a janela diz por quê', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    processes.connections.markInUse(ERP_CONNECTION.connectionId);
    await openConnections(page);

    await page.getByRole('button', { name: 'Remover a conexão ERP' }).click();
    const dialog = page.getByRole('dialog', { name: 'Remover conexão' });
    await dialog.getByRole('button', { name: 'Remover' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      'Esta conexão é usada por uma versão publicada de um processo e não pode ser removida.',
    );
    expect(
      processes.connections.find(ERP_CONNECTION.connectionId),
    ).toMatchObject({ revision: 1 });
  });

  test('o destino que o serviço recusa volta junto do campo, e nada é criado', async ({
    page,
    processes,
  }) => {
    await openConnections(page);
    const dialog = await openCreation(page);

    await fillForm(dialog, {
      Nome: 'Arquivos',
      'URL de destino': 'ftp://arquivos.exemplo.com',
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    const destination = dialog.getByLabel('URL de destino', { exact: true });
    await expect(destination).toHaveAttribute('aria-invalid', 'true');
    await expect(destination).toHaveAccessibleDescription(
      'Destino inválido para o tipo da conexão.',
    );
    await expect(dialog.getByRole('alert')).toContainText(
      'O destino não vale para o tipo da conexão',
    );
    await expect(dialog.getByRole('alert')).toContainText(
      'O destino da conexão HTTP é um endereço http:// ou https://',
    );
    expect(processes.connections.all()).toHaveLength(0);
  });

  test('o nome já usado no espaço volta junto do campo', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(NOTICES_CONNECTION);
    await openConnections(page);
    const dialog = await openCreation(page);

    await fillForm(dialog, {
      Nome: 'avisos',
      'URL de destino': 'https://avisos.exemplo.com',
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    await expect(
      dialog.getByLabel('Nome', { exact: true }),
    ).toHaveAccessibleDescription('Já existe uma conexão com esse nome.');
    expect(processes.connections.all()).toHaveLength(1);
  });

  test('sem workspace:manage, o menu não mostra Conexões e a rota leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(DESIGNER);
    await page.goto('/');

    await openMenuGroup(page, 'Administração');
    await expect(menuLink(page, 'Espaços de trabalho')).toBeVisible();
    await expect(menuLink(page, 'Conexões')).toHaveCount(0);

    await page.goto(CONNECTIONS_ADDRESS);

    await expect(page).toHaveURL(/\/sem-acesso/);
    await expect(
      page.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
  });
});
