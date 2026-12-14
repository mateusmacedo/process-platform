import { expect } from '@playwright/test';
import { ERP_CONNECTION, ERP_SECRET } from './support/connection-seeds';
import {
  fillForm,
  openConnections,
  openCreation,
  openEdition,
} from './support/connections-screen';
import { test } from './support/session-test';

const NEW_SERVER = 'https://erp-novo.exemplo.com';
const NEW_SECRET = 'Bearer s3gr3d0-do-servidor-novo';
const ASKS_FOR_THE_SECRET =
  'Ao trocar o servidor do destino, digite o segredo de novo ou apague o cabeçalho do segredo para tirá-lo.';

test.describe('Conexões: limites e segredo', () => {
  test('a conexão de e-mail guarda as chamadas por minuto e os domínios permitidos, que o serviço normaliza', async ({
    page,
    processes,
  }) => {
    await openConnections(page);
    const dialog = await openCreation(page);

    await dialog.getByLabel('Tipo', { exact: true }).selectOption('email');
    await fillForm(dialog, {
      Nome: 'Avisos de pedidos',
      'Endereço para respostas': 'respostas@exemplo.com',
      'Chamadas por minuto': '120',
      'Domínios de destinatário permitidos':
        'Exemplo.com\nOutro.com.br\nexemplo.com',
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    await expect(
      page.getByText('Conexão "Avisos de pedidos" criada.'),
    ).toBeVisible();
    expect(processes.connections.byName('Avisos de pedidos')).toMatchObject({
      type: 'email',
      destination: 'respostas@exemplo.com',
      ratePerMinute: 120,
      allowedRecipientDomains: ['exemplo.com', 'outro.com.br'],
      secretConfigured: false,
    });

    const edition = await openEdition(page, 'Avisos de pedidos');
    await expect(
      edition.getByLabel('Chamadas por minuto', { exact: true }),
    ).toHaveValue('120');
    await expect(
      edition.getByLabel('Domínios de destinatário permitidos', {
        exact: true,
      }),
    ).toHaveValue('exemplo.com\noutro.com.br');
  });

  test('trocar o servidor de uma conexão com segredo pede o segredo de novo antes de enviar, e o servidor novo recebe o que a pessoa digitou', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openConnections(page);
    const dialog = await openEdition(page, 'ERP');

    await fillForm(dialog, { 'URL de destino': NEW_SERVER });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    const secret = dialog.getByLabel('Segredo', { exact: true });
    await expect(secret).toHaveAttribute('aria-invalid', 'true');
    await expect(secret).toHaveAccessibleDescription(ASKS_FOR_THE_SECRET);
    expect(
      processes.connections.find(ERP_CONNECTION.connectionId),
    ).toMatchObject({ destination: ERP_CONNECTION.destination, revision: 1 });
    expect(processes.connections.secretOf(ERP_CONNECTION.connectionId)).toBe(
      ERP_SECRET,
    );

    await fillForm(dialog, { Segredo: NEW_SECRET });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Conexão "ERP" atualizada.')).toBeVisible();
    expect(
      processes.connections.find(ERP_CONNECTION.connectionId),
    ).toMatchObject({ destination: NEW_SERVER, secretConfigured: true });
    expect(processes.connections.secretOf(ERP_CONNECTION.connectionId)).toBe(
      NEW_SECRET,
    );
  });

  test('a pessoa troca o servidor tirando o segredo, ao apagar o cabeçalho dele', async ({
    page,
    processes,
  }) => {
    processes.connections.seed(ERP_CONNECTION);
    await openConnections(page);
    const dialog = await openEdition(page, 'ERP');

    await fillForm(dialog, {
      'URL de destino': NEW_SERVER,
      'Cabeçalho do segredo': '',
    });
    await dialog.getByRole('button', { name: 'Salvar alterações' }).click();

    await expect(page.getByText('Conexão "ERP" atualizada.')).toBeVisible();
    expect(
      processes.connections.find(ERP_CONNECTION.connectionId),
    ).toMatchObject({
      destination: NEW_SERVER,
      secretConfigured: false,
      authHeader: null,
    });
    expect(
      processes.connections.secretOf(ERP_CONNECTION.connectionId),
    ).toBeUndefined();
  });

  test('o serviço recusa a porta fora de 80 e 443 e o segredo em http://, e o aviso diz o motivo', async ({
    page,
    processes,
  }) => {
    await openConnections(page);
    const dialog = await openCreation(page);

    await fillForm(dialog, {
      Nome: 'Legado',
      'URL de destino': 'https://legado.exemplo.com:8443',
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'O destino da conexão HTTP usa a porta 80 ou a 443.',
    );
    await fillForm(dialog, {
      'URL de destino': 'http://legado.exemplo.com',
      'Cabeçalho do segredo': 'Authorization',
      Segredo: NEW_SECRET,
    });
    await dialog.getByRole('button', { name: 'Criar conexão' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      'A conexão com segredo só aceita destino https://',
    );
    expect(processes.connections.all()).toHaveLength(0);
  });
});
