import { expect, type Locator, type Page } from '@playwright/test';
import { BRUNO, CARLA } from './support/access-seeds';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';
import { menuLink, openByMenu, openMenuGroup } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const ADMINISTRATORS = 'Pessoas que administram a plataforma';
const LAST_ADMINISTRATOR = 'Esta é a última pessoa que administra a plataforma';

function row(page: Page, name: string): Locator {
  return page.getByRole('row', { name: new RegExp(name) });
}

async function openPeople(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: 'Administração', item: 'Pessoas' });
  await expect(
    page.getByRole('heading', { level: 1, name: 'Pessoas' }),
  ).toBeVisible();
}

function createForm(page: Page): Locator {
  return page.locator('form').filter({
    has: page.getByRole('heading', { name: 'Criar pessoa' }),
  });
}

async function search(page: Page, text: string) {
  await page.getByLabel('Buscar pessoa por nome ou e-mail').fill(text);
  await page.getByRole('button', { name: 'Buscar' }).click();
}

test.describe('administração: quem entra', () => {
  test('o item Pessoas aparece no menu de quem administra a plataforma', async ({
    page,
    access,
  }) => {
    access.seedPerson(BRUNO, { administrator: true });
    await page.goto('/');

    await openMenuGroup(page, 'Administração');

    await expect(menuLink(page, 'Pessoas')).toHaveAttribute(
      'href',
      inWorkspace('/administracao/pessoas'),
    );
    await openPeople(page);
    await expect(
      page.getByRole('table', { name: ADMINISTRATORS }).getByRole('row'),
    ).toHaveCount(3);
  });

  test('quem não administra a plataforma não vê o item e a página leva a /sem-acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/');
    await openMenuGroup(page, 'Administração');
    await expect(menuLink(page, 'Espaços de trabalho')).toBeVisible();
    await expect(menuLink(page, 'Pessoas')).toHaveCount(0);

    await page.goto('/administracao/pessoas');

    await expect(page).toHaveURL(inWorkspace('/sem-acesso'));
    await expect(
      page.getByRole('heading', {
        level: 1,
        name: 'Esta área não está liberada para você',
      }),
    ).toBeVisible();
  });
});

test.describe('administração: criar pessoa', () => {
  test('cria a pessoa, mostra o convite e a lista passa a mostrá-la', async ({
    page,
    access,
  }) => {
    await openPeople(page);

    const form = createForm(page);
    await form.getByLabel('E-mail', { exact: true }).fill('diego@exemplo.com');
    await form.getByLabel('Nome', { exact: true }).fill('Diego Alves');
    await form.getByRole('button', { name: 'Criar pessoa' }).click();

    await expect(
      page.getByText(
        'Pessoa "Diego Alves" criada. O convite foi enviado para diego@exemplo.com.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('heading', { level: 2, name: 'Pessoa criada' }),
    ).toBeVisible();
    await expect(row(page, 'Diego Alves')).toContainText('Sem administração');
    expect(access.searchPeople('diego').map((person) => person.email)).toEqual([
      'diego@exemplo.com',
    ]);
  });

  test('identity_exists: o e-mail que já existe mostra a mensagem e não cria', async ({
    page,
    access,
  }) => {
    access.seedPerson(CARLA);
    await openPeople(page);

    const form = createForm(page);
    await form.getByLabel('E-mail', { exact: true }).fill('carla@exemplo.com');
    await form.getByLabel('Nome', { exact: true }).fill('Outra Carla');
    await form.getByRole('button', { name: 'Criar pessoa' }).click();

    await expect(form.getByRole('alert')).toHaveText(
      'A pessoa já existe no provedor de identidade.',
    );
    expect(access.searchPeople('carla')).toHaveLength(1);
  });
});

test.describe('administração: conceder e retirar a administração', () => {
  test('concede a administração a quem a busca achou, e retira com confirmação', async ({
    page,
    access,
  }) => {
    access.seedPerson(CARLA);
    await openPeople(page);

    await search(page, 'carla');
    const carla = row(page, 'Carla Dias');
    await expect(carla).toContainText('Sem administração');
    await carla
      .getByRole('button', {
        name: 'Conceder a administração da plataforma a Carla Dias',
      })
      .click();

    await expect(
      page.getByText('Carla Dias agora administra a plataforma.'),
    ).toBeVisible();
    await expect(carla).toContainText('Administra a plataforma');
    expect(access.isAdministrator('person-carla')).toBe(true);

    await carla
      .getByRole('button', {
        name: 'Retirar a administração da plataforma de Carla Dias',
      })
      .click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('strong')).toHaveText('Carla Dias');
    await dialog.getByRole('button', { name: 'Retirar administração' }).click();

    await expect(
      page.getByText('Carla Dias não administra mais a plataforma.'),
    ).toBeVisible();
    await expect(carla).toContainText('Sem administração');
    expect(access.isAdministrator('person-carla')).toBe(false);
  });

  test('cancelar a retirada mantém a administração', async ({
    page,
    access,
  }) => {
    access.seedPerson(BRUNO, { administrator: true });
    await openPeople(page);

    await row(page, 'Bruno Lima')
      .getByRole('button', {
        name: 'Retirar a administração da plataforma de Bruno Lima',
      })
      .click();
    await page
      .getByRole('dialog')
      .getByRole('button', { name: 'Cancelar' })
      .click();

    await expect(page.getByRole('dialog')).toHaveCount(0);
    expect(access.isAdministrator('person-bruno')).toBe(true);
  });

  test('last_platform_admin: a última pessoa que administra não perde a administração', async ({
    page,
    access,
  }) => {
    await openPeople(page);

    await row(page, 'Usuário')
      .getByRole('button', {
        name: 'Retirar a administração da plataforma de Usuário',
      })
      .click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Retirar administração' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(LAST_ADMINISTRATOR);
    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    await expect(row(page, 'Usuário')).toContainText('Administra a plataforma');
    expect(access.isAdministrator('person-e2e')).toBe(true);
  });
});

test.describe('administração: desativar e reativar', () => {
  test('desativa com confirmação, mostra o selo Inativa e reativa', async ({
    page,
    access,
  }) => {
    access.seedPerson(BRUNO, { administrator: true });
    await openPeople(page);
    const bruno = row(page, 'Bruno Lima');
    await expect(bruno).not.toContainText('Inativa');

    await bruno.getByRole('button', { name: 'Desativar Bruno Lima' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('strong')).toHaveText('Bruno Lima');
    await dialog
      .getByRole('button', { name: 'Desativar', exact: true })
      .click();

    await expect(page.getByText('Bruno Lima foi desativada.')).toBeVisible();
    await expect(bruno).toContainText('Inativa');
    expect(access.person('person-bruno').active).toBe(false);

    await bruno.getByRole('button', { name: 'Reativar Bruno Lima' }).click();

    await expect(
      page.getByText('Bruno Lima foi reativada e pode entrar de novo.'),
    ).toBeVisible();
    await expect(bruno).not.toContainText('Inativa');
    expect(access.person('person-bruno').active).toBe(true);
  });

  test('last_platform_admin: a última pessoa ativa que administra não é desativada', async ({
    page,
    access,
  }) => {
    await openPeople(page);

    await row(page, 'Usuário')
      .getByRole('button', { name: 'Desativar Usuário' })
      .click();
    const dialog = page.getByRole('dialog');
    await dialog
      .getByRole('button', { name: 'Desativar', exact: true })
      .click();

    await expect(dialog.getByRole('alert')).toHaveText(LAST_ADMINISTRATOR);
    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    await expect(row(page, 'Usuário')).not.toContainText('Inativa');
    expect(access.person('person-e2e').active).toBe(true);
  });

  test('a linha da busca reflete desativar, reativar e conceder a administração', async ({
    page,
    access,
  }) => {
    access.seedPerson(CARLA);
    await openPeople(page);
    await search(page, 'carla');
    const carla = row(page, 'Carla Dias');
    await expect(carla).not.toContainText('Inativa');

    await carla.getByRole('button', { name: 'Desativar Carla Dias' }).click();
    await page
      .getByRole('dialog')
      .getByRole('button', { name: 'Desativar', exact: true })
      .click();
    await expect(carla).toContainText('Inativa');

    await carla.getByRole('button', { name: 'Reativar Carla Dias' }).click();
    await expect(carla).not.toContainText('Inativa');

    await carla
      .getByRole('button', {
        name: 'Conceder a administração da plataforma a Carla Dias',
      })
      .click();
    await expect(carla).toContainText('Administra a plataforma');
  });
});
