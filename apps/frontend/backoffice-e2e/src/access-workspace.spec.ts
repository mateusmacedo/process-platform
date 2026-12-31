import { expect } from '@playwright/test';
import {
  LEGAL_ADDRESS,
  legalWorkspace,
  salesWorkspace,
} from './support/access-seeds';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';
import { inWorkspace } from './support/workspaces';

const OTHER_PERSON_ME = {
  id: 'person-ana',
  name: 'Ana Souza',
  email: 'ana@e2e.local',
  active: true,
  platformAdmin: false,
};

test.describe('espaço de trabalho: renomear e excluir', () => {
  test('renomeia o espaço pelo diálogo e a página mostra o nome novo', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Renomear espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do espaço').fill('Jurídico Contratos');
    await dialog.getByRole('button', { name: 'Salvar nome' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico Contratos' }),
    ).toBeVisible();
    await expect(dialog).toHaveCount(0);
    expect(access.workspace('w-legal').name).toBe('Jurídico Contratos');
  });

  test('depois de renomear, o aviso de sucesso aparece', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Renomear espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do espaço').fill('Jurídico Contratos');
    await dialog.getByRole('button', { name: 'Salvar nome' }).click();

    await expect(
      page.getByText('Espaço renomeado para "Jurídico Contratos".'),
    ).toBeVisible();
  });

  test('o que outra pessoa renomeou recusa a gravação, mostra o nome atual, conserva o digitado e grava na segunda vez', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();
    access.renameElsewhere({
      workspaceId: 'w-legal',
      name: 'Jurídico (outra pessoa)',
    });

    await page.getByRole('button', { name: 'Renomear espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do espaço').fill('Contratos');
    await dialog.getByRole('button', { name: 'Salvar nome' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'Este registro foi alterado por outra pessoa',
    );
    await expect(dialog.getByRole('alert')).toContainText(
      'Valor atual: Jurídico (outra pessoa)',
    );
    await expect(dialog.getByLabel('Nome do espaço')).toHaveValue('Contratos');

    await dialog.getByRole('button', { name: 'Salvar nome' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: 'Contratos' }),
    ).toBeVisible();
  });

  test('cancelar o diálogo de renomear não grava nada', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Renomear espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do espaço').fill('Outro nome');
    await dialog.getByRole('button', { name: 'Cancelar' }).click();

    await expect(dialog).toHaveCount(0);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();
    expect(access.workspace('w-legal').name).toBe('Jurídico');
  });

  test('a confirmação de excluir cita o nome, e confirmar exclui o espaço no serviço', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.seedWorkspace(salesWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Excluir espaço' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('strong')).toHaveText('Jurídico');
    await dialog.getByRole('button', { name: 'Excluir espaço' }).click();

    await expect.poll(() => access.find('w-legal')).toBeUndefined();
    expect(access.find('w-sales')).toBeDefined();
  });

  test('depois de excluir, a pessoa volta à lista sem o espaço', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    access.seedWorkspace(salesWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Excluir espaço' }).click();
    await page
      .getByRole('dialog')
      .getByRole('button', { name: 'Excluir espaço' })
      .click();

    await expect(page).toHaveURL(inWorkspace('/administracao/espacos'));
    const list = page.getByRole('list', { name: 'Espaços de trabalho' });
    await expect(list.getByRole('link', { name: 'Vendas' })).toBeVisible();
    await expect(list.getByRole('link', { name: 'Jurídico' })).toHaveCount(0);
  });

  test('cancelar a exclusão mantém o espaço', async ({ page, access }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Excluir espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Cancelar' }).click();

    await expect(dialog).toHaveCount(0);
    await expect(page).toHaveURL(
      inWorkspace('/administracao/espacos/espaco?id=w-legal'),
    );
    expect(access.find('w-legal')).toBeDefined();
  });

  test('o que outra pessoa renomeou recusa a exclusão, mostra o nome atual e mantém o espaço', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();
    access.renameElsewhere({ workspaceId: 'w-legal', name: 'Jurídico 2' });

    await page.getByRole('button', { name: 'Excluir espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('button', { name: 'Excluir espaço' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'Valor atual: Jurídico 2',
    );
    expect(access.find('w-legal')).toBeDefined();
  });
});

test.describe('espaço de trabalho: o que cada permissão libera', () => {
  test('quem só lê o espaço não vê renomear, excluir, convidar nem papéis novos', async ({
    page,
    access,
    signIn,
  }) => {
    await signIn(SIGNED_IN_OTHER_PERSON);
    access.signInAs(OTHER_PERSON_ME);
    access.seedWorkspace(legalWorkspace({ permissions: ['boards:read'] }));
    await page.goto(LEGAL_ADDRESS);

    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();
    await expect(
      page.getByText(
        'Você pode ver os membros deste espaço, mas não alterá-los.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Renomear espaço' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Excluir espaço' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Convidar pessoa' }),
    ).toHaveCount(0);

    await page.getByRole('tab', { name: 'Papéis' }).click();

    await expect(
      page.getByText(
        'Você pode ver os papéis deste espaço, mas não alterá-los.',
      ),
    ).toBeVisible();
    await expect(page.getByRole('button', { name: 'Novo papel' })).toHaveCount(
      0,
    );
    await expect(
      page.getByRole('button', { name: /^Excluir o papel/ }),
    ).toHaveCount(0);
  });

  test('cada permissão libera só o próprio controle', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace({ permissions: ['roles:manage'] }));
    await page.goto(LEGAL_ADDRESS);

    await expect(
      page.getByRole('heading', { level: 1, name: 'Jurídico' }),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Renomear espaço' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Convidar pessoa' }),
    ).toHaveCount(0);

    await page.getByRole('tab', { name: 'Papéis' }).click();

    await expect(
      page.getByRole('button', { name: 'Novo papel' }),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Excluir o papel Leitor' }),
    ).toBeVisible();
  });

  test('só members:manage libera o convite, e só workspace:manage, renomear e excluir', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace({ permissions: ['members:manage'] }));
    await page.goto(LEGAL_ADDRESS);

    await expect(
      page.getByRole('button', { name: 'Convidar pessoa' }),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Renomear espaço' }),
    ).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Excluir espaço' }),
    ).toHaveCount(0);
  });
});

test.describe('espaço de trabalho: duas pessoas no mesmo registro', () => {
  test('quem grava por último sobre a leitura antiga é recusado e não apaga o que a outra pessoa fez', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);
    await page.getByRole('button', { name: 'Renomear espaço' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome do espaço').fill('Contratos');

    access.renameElsewhere({ workspaceId: 'w-legal', name: 'Contencioso' });
    await dialog.getByRole('button', { name: 'Salvar nome' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'Valor atual: Contencioso',
    );
    expect(access.find('w-legal')?.name).toBe('Contencioso');
  });
});
