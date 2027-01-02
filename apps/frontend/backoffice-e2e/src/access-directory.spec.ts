import { expect, type Page } from '@playwright/test';
import {
  LEGAL_ADDRESS,
  legalWorkspace,
  SOUTH_UNIT,
  TAX_GROUP,
} from './support/access-seeds';
import { test } from './support/session-test';

const NEW_GROUP = 'Novo grupo, cargo ou unidade';

/** O espaço Jurídico com o grupo Fiscal, que tem a Ana, e a unidade Filial Sul, sem ninguém. */
function legalWithDirectory() {
  return legalWorkspace({ groups: [TAX_GROUP, SOUTH_UNIT] });
}

async function openDirectory(page: Page) {
  await page.goto(LEGAL_ADDRESS);
  await page.getByRole('tab', { name: 'Diretório' }).click();
}

function section(page: Page, name: string) {
  return page.getByRole('region', { name, exact: true });
}

function memberRow(page: Page, name: RegExp) {
  return page
    .getByRole('table', { name: 'Membros de Jurídico' })
    .getByRole('row', { name });
}

test.describe('diretório do espaço: grupos, cargos e unidades', () => {
  test('o espaço sem diretório oferece criar o primeiro, e o cargo criado aparece com as pessoas', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await openDirectory(page);
    await expect(
      page.getByText('Nenhum grupo, cargo ou unidade.'),
    ).toBeVisible();

    await page.getByRole('button', { name: NEW_GROUP }).click();
    const dialog = page.getByRole('dialog', { name: NEW_GROUP });
    await dialog.getByLabel('Tipo', { exact: true }).selectOption('position');
    await dialog.getByLabel('Nome', { exact: true }).fill(' Gerente ');
    await dialog.getByRole('checkbox', { name: /Ana Souza/ }).check();
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(page.getByText('Cargo "Gerente" salvo.')).toBeVisible();
    await expect(dialog).toHaveCount(0);
    const created = section(page, 'Cargos').getByRole('listitem');
    await expect(created).toHaveCount(1);
    await expect(created).toContainText('Gerente');
    await expect(created).toContainText('1 pessoa: Ana Souza');
    expect(access.workspace('w-legal').groups).toMatchObject([
      { kind: 'position', name: 'Gerente', members: ['person-ana'] },
    ]);
  });

  test('altera o nome e as pessoas de um grupo', async ({ page, access }) => {
    access.seedWorkspace(legalWithDirectory());
    await openDirectory(page);

    await page.getByRole('button', { name: 'Editar o grupo Fiscal' }).click();
    const dialog = page.getByRole('dialog', { name: 'Editar o grupo Fiscal' });
    await expect(
      dialog.getByRole('checkbox', { name: /Ana Souza/ }),
    ).toBeChecked();
    await expect(dialog.getByLabel('Tipo', { exact: true })).toHaveCount(0);
    await dialog.getByLabel('Nome', { exact: true }).fill('Tributário');
    await dialog.getByRole('checkbox', { name: /Ana Souza/ }).uncheck();
    await dialog.getByRole('checkbox', { name: /Usuário/ }).check();
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Grupo "Tributário" salvo.')).toBeVisible();
    await expect(section(page, 'Grupos').getByRole('listitem')).toContainText(
      '1 pessoa: Usuário',
    );
    expect(access.workspace('w-legal').groups).toContainEqual({
      id: 'g-tax',
      kind: 'group',
      name: 'Tributário',
      members: ['person-e2e'],
      revision: 2,
    });
  });

  test('group_name_taken: mostra o motivo no campo, e outro nome grava', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWithDirectory());
    await openDirectory(page);

    await page.getByRole('button', { name: NEW_GROUP }).click();
    const dialog = page.getByRole('dialog', { name: NEW_GROUP });
    const name = dialog.getByLabel('Nome', { exact: true });
    await name.fill('FISCAL');
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(
      'Já existe outro grupo, cargo ou unidade do mesmo tipo com esse nome.',
    );
    await expect(name).toHaveAttribute('aria-invalid', 'true');

    await name.fill('Fiscal de exportação');
    await expect(dialog.getByRole('alert')).toHaveCount(0);
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(
      page.getByText('Grupo "Fiscal de exportação" salvo.'),
    ).toBeVisible();
    await expect(section(page, 'Grupos').getByRole('listitem')).toHaveCount(2);
  });

  test('o mesmo nome vale em outro tipo', async ({ page, access }) => {
    access.seedWorkspace(legalWithDirectory());
    await openDirectory(page);

    await page.getByRole('button', { name: NEW_GROUP }).click();
    const dialog = page.getByRole('dialog', { name: NEW_GROUP });
    await dialog.getByLabel('Tipo', { exact: true }).selectOption('unit');
    await dialog.getByLabel('Nome', { exact: true }).fill('Fiscal');
    await dialog.getByRole('button', { name: 'Criar' }).click();

    await expect(page.getByText('Unidade "Fiscal" salva.')).toBeVisible();
    await expect(section(page, 'Unidades').getByRole('listitem')).toHaveCount(
      2,
    );
  });

  test('a edição de outra pessoa mostra o valor atual, e a nova tentativa grava', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWithDirectory());
    await openDirectory(page);

    await page
      .getByRole('button', { name: 'Editar a unidade Filial Sul' })
      .click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Nome', { exact: true }).fill('Filial Norte');
    access.changeGroup({
      workspaceId: 'w-legal',
      groupId: SOUTH_UNIT.id,
      name: 'Filial Sudeste',
      members: SOUTH_UNIT.members,
    });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();
    await expect(dialog.getByRole('alert')).toContainText(
      'Valor atual: Filial Sudeste',
    );
    await expect(dialog.getByLabel('Nome', { exact: true })).toHaveValue(
      'Filial Norte',
    );

    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Unidade "Filial Norte" salva.')).toBeVisible();
    await expect(section(page, 'Unidades')).toContainText('Filial Norte');
  });

  test('exclui um grupo com pessoas depois de confirmar', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWithDirectory());
    await openDirectory(page);

    await page.getByRole('button', { name: 'Excluir o grupo Fiscal' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('strong')).toHaveText('Fiscal');
    await dialog.getByRole('button', { name: 'Excluir grupo' }).click();

    await expect(page.getByText('Grupo "Fiscal" excluído.')).toBeVisible();
    await expect(section(page, 'Grupos')).toContainText('Nenhum grupo.');
    expect(access.workspace('w-legal').groups.map((group) => group.id)).toEqual(
      ['u-south'],
    );
  });

  test('quem não administra o espaço vê o diretório sem os controles', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(
      legalWorkspace({
        groups: [TAX_GROUP],
        permissions: ['members:manage', 'roles:manage'],
      }),
    );
    await openDirectory(page);

    await expect(section(page, 'Grupos')).toContainText('1 pessoa: Ana Souza');
    await expect(
      page.getByText(
        'Você pode ver os grupos, cargos e unidades deste espaço, mas não alterá-los.',
      ),
    ).toBeVisible();
    await expect(page.getByRole('button', { name: NEW_GROUP })).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: /^(Editar|Excluir)/ }),
    ).toHaveCount(0);
    await page.getByRole('tab', { name: 'Membros' }).click();
    await expect(
      page.getByRole('button', { name: /^Editar os atributos/ }),
    ).toHaveCount(0);
  });
});

test.describe('diretório do espaço: atributos do membro', () => {
  test('inclui um atributo só com o teclado, e a linha do membro o mostra', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page
      .getByRole('button', { name: 'Editar os atributos de Ana Souza' })
      .press('Enter');
    const dialog = page.getByRole('dialog', { name: 'Atributos de Ana Souza' });
    await expect(dialog).toBeFocused();
    await dialog
      .getByRole('button', { name: 'Adicionar atributo' })
      .press('Enter');
    await expect(dialog.getByLabel('Chave do atributo 1')).toBeFocused();
    await page.keyboard.type('regiao');
    await page.keyboard.press('Tab');
    await page.keyboard.type('Sul');
    await page.keyboard.press('Enter');

    await expect(
      page.getByText('Atributos de Ana Souza atualizados.'),
    ).toBeVisible();
    await expect(memberRow(page, /Ana Souza/)).toContainText('regiao: Sul');
    const ana = access
      .workspace('w-legal')
      .members.find((member) => member.personId === 'person-ana');
    expect(ana?.attributes).toEqual({ regiao: 'Sul' });
  });

  test('a chave fora do formato não chega ao serviço', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWorkspace());
    await page.goto(LEGAL_ADDRESS);

    await page
      .getByRole('button', { name: 'Editar os atributos de Ana Souza' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Atributos de Ana Souza' });
    await dialog.getByRole('button', { name: 'Adicionar atributo' }).click();
    await dialog.getByLabel('Chave do atributo 1').fill('Região');
    await dialog.getByLabel('Valor do atributo 1').fill('Sul');
    await dialog.getByRole('button', { name: 'Salvar atributos' }).click();

    await expect(dialog.getByLabel('Chave do atributo 1')).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    await expect(dialog.getByText(/^Comece com letra minúscula/)).toBeVisible();

    await dialog.getByLabel('Chave do atributo 1').fill('regiao');
    await dialog.getByRole('button', { name: 'Salvar atributos' }).click();

    await expect(memberRow(page, /Ana Souza/)).toContainText('regiao: Sul');
  });

  test('quem sai do espaço sai também dos agrupamentos', async ({
    page,
    access,
  }) => {
    access.seedWorkspace(legalWithDirectory());
    await page.goto(LEGAL_ADDRESS);

    await page.getByRole('button', { name: 'Remover Ana Souza' }).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog).toContainText(
      'A pessoa também sai dos grupos, cargos e unidades em que está.',
    );
    await dialog.getByRole('button', { name: 'Remover' }).click();
    await expect(
      page.getByText('Ana Souza não participa mais de Jurídico.'),
    ).toBeVisible();

    await page.getByRole('tab', { name: 'Diretório' }).click();

    await expect(section(page, 'Grupos').getByRole('listitem')).toContainText(
      'Ninguém ainda.',
    );
  });
});
