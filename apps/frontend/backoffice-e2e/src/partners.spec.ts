import { expect } from '@playwright/test';
import { BANK_ROLE, STATIONERY_COMPANY } from './support/partner-seeds';
import {
  createPartner,
  expectPartnerRows,
  filterByType,
  openPartnerCreation,
  openPartnerEdition,
  openPartners,
  PARTNERS_ADDRESS,
} from './support/partners-screen';
import {
  PURCHASE_COLLABORATION,
  processWithCollaboration,
} from './support/process-collaboration-sample';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './support/process-documents';
import { canvas } from './support/process-editor-screen';
import {
  BOARD_PERMISSIONS,
  memberSession,
  PROCESS_PERMISSIONS,
  test,
} from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const EMPTY_TEXT = 'Nenhum parceiro cadastrado.';
const COMPANY_ROW = {
  name: 'Papelaria Aurora',
  type: 'Empresa',
  description: 'Fornecedora de papel',
};
const ROLE_ROW = { name: 'Banco', type: 'Papel', description: 'Sem descrição' };

/** Quem desenha processos e lê o quadro, sem administrar o espaço (`workspace:manage`) nem a plataforma. */
const DESIGNER = memberSession({
  person: { personId: 'person-bruno', name: 'Bruno Lima' },
  permissions: [...BOARD_PERMISSIONS, ...PROCESS_PERMISSIONS],
});

test.describe('Parceiros', () => {
  test('sem parceiro no espaço, a tela aberta pelo menu mostra o estado vazio', async ({
    page,
  }) => {
    await page.goto('/');

    await openByMenu({ page, group: 'Administração', item: 'Parceiros' });

    await expect(page).toHaveURL(inWorkspace(PARTNERS_ADDRESS));
    await expect(page.getByText(EMPTY_TEXT)).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Novo parceiro' }),
    ).toBeVisible();
  });

  test('cria uma empresa e um papel e acha cada um na lista filtrada por tipo', async ({
    page,
    processes,
  }) => {
    await openPartners(page);

    await createPartner(page, COMPANY_ROW);
    await createPartner(page, { type: 'Papel', name: 'Banco' });

    await expectPartnerRows(page, [COMPANY_ROW, ROLE_ROW]);
    await filterByType(page, 'Empresa');
    await expectPartnerRows(page, [COMPANY_ROW]);
    await filterByType(page, 'Papel');
    await expectPartnerRows(page, [ROLE_ROW]);
    await filterByType(page, 'Todos os tipos');
    await expectPartnerRows(page, [COMPANY_ROW, ROLE_ROW]);
    expect(processes.partners.list()).toMatchObject([
      {
        type: 'entity',
        name: 'Papelaria Aurora',
        description: 'Fornecedora de papel',
      },
      { type: 'role', name: 'Banco', description: null },
    ]);
  });

  test('muda o nome e a descrição sem perder os valores de extensão', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    await openPartners(page);

    const dialog = await openPartnerEdition(page, STATIONERY_COMPANY.name);
    await expect(dialog.getByLabel('Tipo', { exact: true })).toBeDisabled();
    await dialog.getByLabel('Nome', { exact: true }).fill('Aurora Papéis');
    await dialog.getByLabel('Descrição', { exact: true }).fill('Gráfica');
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(
      page.getByText('Parceiro "Aurora Papéis" atualizado.'),
    ).toBeVisible();
    await expectPartnerRows(page, [
      { name: 'Aurora Papéis', type: 'Empresa', description: 'Gráfica' },
    ]);
    expect(processes.partners.get(STATIONERY_COMPANY.partnerId)).toMatchObject({
      name: 'Aurora Papéis',
      description: 'Gráfica',
      extensionElements: { cnpj: '00.000.000/0001-00' },
      revision: 2,
    });
  });

  test('o nome já usado no mesmo tipo volta junto do campo, e nada é criado', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    await openPartners(page);
    const dialog = await openPartnerCreation(page);
    const name = dialog.getByLabel('Nome', { exact: true });

    await name.fill('papelaria aurora');
    await dialog.getByRole('button', { name: 'Criar parceiro' }).click();

    await expect(name).toHaveAttribute('aria-invalid', 'true');
    await expect(name).toHaveAccessibleDescription(
      'Já existe um parceiro do mesmo tipo com esse nome.',
    );
    await expect(dialog.getByRole('alert')).toHaveText(
      'Já existe um parceiro do mesmo tipo com esse nome neste espaço.',
    );
    expect(processes.partners.list()).toHaveLength(1);
  });

  test('remove o parceiro confirmado na janela e mantém os outros', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    processes.partners.seed(BANK_ROLE);
    await openPartners(page);

    await page
      .getByRole('button', { name: 'Remover o parceiro Papelaria Aurora' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Remover parceiro' });
    await dialog.getByRole('button', { name: 'Remover' }).click();

    await expect(
      page.getByText('Parceiro "Papelaria Aurora" removido.'),
    ).toBeVisible();
    await expectPartnerRows(page, [ROLE_ROW]);
    expect(processes.partners.list()).toMatchObject([{ name: 'Banco' }]);
  });

  test('diz em que processos o parceiro é usado e leva ao editor de cada um', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    processes.seed(
      processWithCollaboration({
        collaboration: PURCHASE_COLLABORATION,
        published: true,
      }),
    );
    await openPartners(page);

    await page
      .getByRole('button', { name: 'Onde é usado o parceiro Papelaria Aurora' })
      .click();
    const dialog = page.getByRole('dialog', {
      name: 'Onde Papelaria Aurora é usado',
    });
    await expect(
      dialog
        .getByRole('list', { name: 'Processos que usam o parceiro' })
        .getByRole('listitem'),
    ).toHaveText([`${EXAMPLE_PROCESS}, versão 1`]);
    await dialog.getByRole('link', { name: EXAMPLE_PROCESS }).click();

    await expect(page).toHaveURL(
      inWorkspace(`/processos?processo=${MAIN_PROCESS_ID}`),
    );
    await expect(canvas(page)).toBeVisible();
  });

  test('o parceiro citado só no rascunho não conta como usado e pode sair', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    processes.seed(
      processWithCollaboration({ collaboration: PURCHASE_COLLABORATION }),
    );
    await openPartners(page);

    await page
      .getByRole('button', { name: 'Onde é usado o parceiro Papelaria Aurora' })
      .click();
    const usage = page.getByRole('dialog', {
      name: 'Onde Papelaria Aurora é usado',
    });
    await expect(
      usage.getByText(
        'Nenhuma versão publicada de processo usa este parceiro.',
      ),
    ).toBeVisible();
    await usage.getByRole('button', { name: 'Fechar', exact: true }).click();
    await page
      .getByRole('button', { name: 'Remover o parceiro Papelaria Aurora' })
      .click();
    await page
      .getByRole('dialog', { name: 'Remover parceiro' })
      .getByRole('button', { name: 'Remover' })
      .click();

    await expect(page.getByText(EMPTY_TEXT)).toBeVisible();
    expect(processes.partners.list()).toHaveLength(0);
  });

  test('recusa remover o parceiro em uso, com o motivo e os processos', async ({
    page,
    processes,
  }) => {
    processes.partners.seed(STATIONERY_COMPANY);
    processes.seed(
      processWithCollaboration({
        collaboration: PURCHASE_COLLABORATION,
        published: true,
      }),
    );
    await openPartners(page);

    await page
      .getByRole('button', { name: 'Remover o parceiro Papelaria Aurora' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Remover parceiro' });
    await dialog.getByRole('button', { name: 'Remover' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      'Este parceiro não pode sair, porque versões publicadas de processos o usam.',
    );
    await expect(
      dialog
        .getByRole('list', { name: 'Processos que usam o parceiro' })
        .getByRole('listitem'),
    ).toHaveText([`${EXAMPLE_PROCESS}, versão 1`]);
    await expect(
      dialog.getByRole('link', { name: EXAMPLE_PROCESS }),
    ).toHaveAttribute(
      'href',
      inWorkspace(`/processos?processo=${MAIN_PROCESS_ID}`),
    );
    expect(processes.partners.list()).toHaveLength(1);
  });

  test('sem workspace:manage, o menu não mostra Parceiros e a rota leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(DESIGNER);
    await page.goto('/');

    await openMenuGroup(page, 'Administração');
    await expect(menuLink(page, 'Espaços de trabalho')).toBeVisible();
    await expect(menuLink(page, 'Parceiros')).toHaveCount(0);

    await page.goto(PARTNERS_ADDRESS);

    await expect(page).toHaveURL(/\/sem-acesso/);
    await expect(
      page.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
  });
});
