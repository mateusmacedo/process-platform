import { expect } from '@playwright/test';
import { legalWorkspace } from './support/access-seeds';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';
import { openUserMenuItem } from './support/user-menu';
import { inWorkspace } from './support/workspaces';

const OTHER_PERSON_ME = {
  id: 'person-ana',
  name: 'Ana Souza',
  email: 'ana@e2e.local',
  active: true,
  platformAdmin: false,
};

test.describe('perfil', () => {
  test('o menu do usuário abre o perfil com o nome, o e-mail, os espaços e as permissões', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.seedWorkspace(
      legalWorkspace({ id: 'w-empty', name: 'Arquivo', permissions: [] }),
    );
    await page.goto('/');

    await openUserMenuItem(page, 'Perfil');

    await expect(page).toHaveURL(inWorkspace('/perfil'));
    await expect(
      page.getByRole('heading', { level: 1, name: 'Perfil' }),
    ).toBeVisible();
    await expect(page.getByRole('definition')).toHaveText([
      'Usuário',
      'usuario@e2e.local',
      'Administra a plataforma',
    ]);
    const workspaces = page.getByRole('list', { name: 'Espaços de trabalho' });
    await expect(workspaces.getByRole('listitem')).toHaveCount(2);
    await expect(
      workspaces.getByRole('listitem').filter({ hasText: 'Jurídico' }),
    ).toContainText(
      'Administrar o espaço, Gerenciar papéis, Gerenciar membros',
    );
    await expect(
      workspaces.getByRole('listitem').filter({ hasText: 'Arquivo' }),
    ).toContainText('Sem permissões neste espaço.');
  });

  test('quem não administra a plataforma não vê a linha da administração', async ({
    page,
    access,
    signIn,
  }) => {
    await signIn(SIGNED_IN_OTHER_PERSON);
    access.signInAs(OTHER_PERSON_ME);
    access.seedWorkspace(legalWorkspace({ permissions: ['boards:read'] }));

    await page.goto('/perfil');

    await expect(page.getByRole('definition')).toHaveText([
      'Ana Souza',
      'ana@e2e.local',
    ]);
    await expect(page.getByText('Ver quadros')).toBeVisible();
  });

  test('leva à tela do painel que troca a senha', async ({ page, access }) => {
    access.seedWorkspace(legalWorkspace());

    await page.goto('/perfil');
    await page.getByRole('link', { name: 'Trocar a senha' }).click();

    await expect(page).toHaveURL('/entrar/recuperar-senha');
    await expect(
      page.getByRole('button', { name: 'Enviar o código' }),
    ).toBeVisible();
  });

  test('mostra o erro de GET /access/me e carrega ao tentar de novo', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.failOperation({
      operation: 'get /me',
      status: 500,
      code: 'internal_error',
      message: 'Falha simulada pelo e2e.',
    });

    await page.goto('/perfil');

    const retry = page.getByRole('button', { name: 'Tentar de novo' });
    await expect(retry).toBeVisible();
    await expect(page.getByRole('definition')).toHaveCount(0);

    access.recover('get /me');
    await retry.click();

    await expect(page.getByRole('definition').first()).toHaveText('Usuário');
    await expect(retry).toHaveCount(0);
  });
});
