import { expect, type Page } from '@playwright/test';
import { LEGAL_ADDRESS, legalWorkspace } from './support/access-seeds';
import { test } from './support/session-test';

async function openRoles(page: Page) {
  await page.goto(LEGAL_ADDRESS);
  await page.getByRole('tab', { name: 'Papéis' }).click();
}

function members(page: Page) {
  return page.getByRole('table', { name: 'Membros de Jurídico' });
}

test.describe('espaço de trabalho: excluir papel', () => {
  test('exclui o papel que ninguém tem, e a lista deixa de mostrá-lo', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await openRoles(page);

    await page.getByRole('button', { name: 'Excluir o papel Leitor' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByText('Leitor', { exact: true })).toBeVisible();
    await dialog.getByRole('button', { name: 'Excluir papel' }).click();

    await expect(page.getByText('Papel "Leitor" excluído.')).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Excluir o papel Leitor' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Excluir o papel Auditoria' }),
    ).toBeVisible();
    expect(access.workspace('w-legal').roles.map((role) => role.id)).toEqual([
      'r-manager',
      'r-auditor',
    ]);
  });

  test('role_in_use: mostra a mensagem do serviço e mantém o papel na lista', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await openRoles(page);

    await page
      .getByRole('button', { name: 'Excluir o papel Auditoria' })
      .click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Excluir papel' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      'O papel está atribuído a membros; tire-o deles antes de excluir',
    );
    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Excluir o papel Auditoria' }),
    ).toBeVisible();
    expect(access.workspace('w-legal').roles).toHaveLength(3);
  });

  test('last_admin_role: o único papel que administra papéis não é excluído', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await openRoles(page);

    await page.getByRole('button', { name: 'Excluir o papel Gestão' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Excluir papel' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      'Este é o último papel que administra papéis neste espaço',
    );
    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    await expect(
      page.getByRole('button', { name: 'Excluir o papel Gestão' }),
    ).toBeVisible();
    expect(access.workspace('w-legal').roles).toHaveLength(3);
  });
});

test.describe('espaço de trabalho: convidar pessoa', () => {
  test('o convite grava a pessoa pendente e a lista mostra o selo', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Convidar pessoa' }).click();
    const form = page.getByRole('form', { name: 'Convidar pessoa' });
    await form.getByLabel('E-mail', { exact: true }).fill('novo@exemplo.com');
    await form.getByLabel('Nome (opcional)').fill('Novo Nome');
    await form.getByLabel('Papel', { exact: true }).selectOption('r-reader');
    await form.getByRole('button', { name: 'Enviar convite' }).click();

    await expect(
      page.getByText('Convite enviado a novo@exemplo.com.'),
    ).toBeVisible();
    await expect(form).toHaveCount(0);
    const row = members(page).getByRole('row', { name: /Novo Nome/ });
    await expect(row).toContainText('Convite pendente');
    await expect(row).toContainText('Leitor');
    await expect(row).toContainText('novo@exemplo.com');
  });

  test('already_member: a pessoa que já participa recebe a mensagem e o formulário fica', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Convidar pessoa' }).click();
    const form = page.getByRole('form', { name: 'Convidar pessoa' });
    await form.getByLabel('E-mail', { exact: true }).fill('ana@e2e.local');
    await form.getByLabel('Papel', { exact: true }).selectOption('r-reader');
    await form.getByRole('button', { name: 'Enviar convite' }).click();

    await expect(form.getByRole('alert')).toHaveText(
      'A pessoa já participa deste espaço',
    );
    await expect(members(page).getByRole('row')).toHaveCount(3);
  });

  test('o envio só liga com e-mail e papel, e cancelar fecha o formulário', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Convidar pessoa' }).click();
    const form = page.getByRole('form', { name: 'Convidar pessoa' });
    const send = form.getByRole('button', { name: 'Enviar convite' });
    await expect(send).toBeDisabled();
    await form.getByLabel('E-mail', { exact: true }).fill('novo@exemplo.com');
    await expect(send).toBeDisabled();
    await form.getByLabel('Papel', { exact: true }).selectOption('r-reader');
    await expect(send).toBeEnabled();

    await form.getByRole('button', { name: 'Cancelar' }).click();

    await expect(form).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Convidar pessoa' }),
    ).toBeVisible();
  });
});
