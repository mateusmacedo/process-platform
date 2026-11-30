import { expect, type Page, type Route } from '@playwright/test';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const LEGAL = {
  id: 'w-legal',
  name: 'Jurídico',
  permissions: ['members:manage', 'roles:manage', 'workspace:manage'],
};

const READER = { id: 'r-reader', name: 'Leitor', permissions: ['boards:read'] };

interface AccessState {
  readonly workspaces: (typeof LEGAL)[];
  readonly roles: (typeof READER)[];
  readonly members: {
    readonly personId: string;
    readonly name: string;
    readonly email: string;
    readonly roles: string[];
  }[];
}

/**
 * WHY: o CI não tem Floci; as rotas `/access/*` do BFF são simuladas no navegador, com o estado guardado aqui, para
 * a tela gravar e reler como faria contra o `access`.
 */
async function simulateAccess(page: Page): Promise<AccessState> {
  const state: AccessState = {
    workspaces: [LEGAL],
    roles: [READER],
    members: [],
  };
  await page.route('**/access/**', (route: Route) => answer(route, state));
  return state;
}

function answer(route: Route, state: AccessState) {
  const request = route.request();
  const { pathname, searchParams } = new URL(request.url());
  const method = request.method();
  if (method === 'GET' && pathname === '/access/workspaces') {
    return route.fulfill({ json: state.workspaces });
  }
  if (method === 'POST' && pathname === '/access/workspaces') {
    const created = {
      id: 'w-new',
      name: request.postDataJSON().name,
      permissions: [],
    };
    state.workspaces.push({ ...created, permissions: LEGAL.permissions });
    return route.fulfill({ status: 201, json: created });
  }
  if (method === 'GET' && pathname === `/access/workspaces/${LEGAL.id}`) {
    return route.fulfill({
      json: { ...LEGAL, roles: state.roles, members: state.members },
    });
  }
  if (method === 'GET' && pathname === '/access/people') {
    const query = searchParams.get('query') ?? '';
    const caio = { id: 'p-caio', name: 'Caio Reis', email: 'caio@example.com' };
    const items = caio.email.includes(query) ? [caio] : [];
    return route.fulfill({ json: { items, nextCursor: null } });
  }
  if (
    method === 'PUT' &&
    pathname.startsWith(`/access/workspaces/${LEGAL.id}/members/`)
  ) {
    const member = {
      personId: 'p-caio',
      name: 'Caio Reis',
      email: 'caio@example.com',
      roles: request.postDataJSON().roles,
    };
    state.members.push(member);
    return route.fulfill({ json: member });
  }
  if (method === 'GET' && pathname === '/access/permissions') {
    return route.fulfill({
      json: ['members:manage', 'roles:manage', 'boards:read'],
    });
  }
  if (
    method === 'POST' &&
    pathname === `/access/workspaces/${LEGAL.id}/roles`
  ) {
    const role = { id: 'r-new', ...request.postDataJSON() };
    state.roles.push(role);
    return route.fulfill({ status: 201, json: role });
  }
  return route.fulfill({
    status: 404,
    json: { error: { code: 'not_found', message: 'Rota não simulada' } },
  });
}

test.describe('administração de acesso', () => {
  test('cria um espaço de trabalho pela lista', async ({ page }) => {
    await simulateAccess(page);
    await page.goto('/');

    await openByMenu({
      page,
      group: 'Administração',
      item: 'Espaços de trabalho',
    });
    await expect(
      page.getByRole('heading', { level: 1, name: 'Espaços de trabalho' }),
    ).toBeVisible();
    await expect(page.getByRole('link', { name: 'Jurídico' })).toBeVisible();
    await page.getByLabel('Novo espaço de trabalho').fill('Vendas');
    await page.getByRole('button', { name: 'Criar' }).click();

    await expect(page.getByText('Espaço "Vendas" criado.')).toBeVisible();
    await expect(page.getByRole('link', { name: 'Vendas' })).toBeVisible();
  });

  test('inclui uma pessoa achada pelo e-mail e cria um papel', async ({
    page,
  }) => {
    await simulateAccess(page);
    await page.goto('/administracao/espacos');
    await page.getByRole('link', { name: 'Jurídico' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();

    await page.getByLabel('Buscar pessoa por nome ou e-mail').fill('caio@');
    await page.getByRole('button', { name: 'Buscar' }).click();
    await page
      .getByRole('list', { name: 'Pessoas encontradas' })
      .getByRole('button', { name: /Caio Reis/ })
      .click();
    await page.getByLabel('Leitor').check();
    await page.getByRole('button', { name: 'Adicionar ao espaço' }).click();

    await expect(
      page.getByText('Caio Reis agora participa de Jurídico.'),
    ).toBeVisible();
    const members = page.getByRole('table', { name: 'Membros de Jurídico' });
    await expect(members.getByRole('row', { name: /Caio Reis/ })).toContainText(
      'Leitor',
    );

    await page.getByRole('tab', { name: 'Papéis' }).click();
    await page.getByRole('button', { name: 'Novo papel' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do papel').fill('Gestor');
    await dialog.getByLabel('Gerenciar membros').check();
    await dialog.getByRole('button', { name: 'Salvar papel' }).click();

    await expect(page.getByText('Papel "Gestor" salvo.')).toBeVisible();
    await expect(
      page.getByText('Gerenciar membros', { exact: true }),
    ).toBeVisible();
  });

  test('sem login, leva para a página de entrar', async ({ page, signIn }) => {
    await signIn(null);

    await page.goto('/administracao/espacos');

    await expect(page).toHaveURL(/\/entrar\?returnTo=/);
    await expect(page.getByRole('link', { name: 'Entrar' })).toBeVisible();
  });
});
