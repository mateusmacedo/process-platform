import { fireEvent, screen, within } from '@testing-library/react';

import { fakeConnectionApi } from '@/shared/api/connection-api-fake';

import {
  clickIn,
  fillField,
  openCreation,
  renderConnections,
} from './connections-test-kit';

describe('ConnectionFormDialog: criar', () => {
  it('cria uma conexão HTTP com cabeçalhos e segredo, e mostra só que há segredo configurado', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();

    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');
    fillField(dialog, 'Capacidade', '8');
    fillField(dialog, 'Chamadas por minuto', '120');
    fillField(dialog, 'Cabeçalho de idempotência', 'Idempotency-Key');
    fillField(dialog, 'Cabeçalho do segredo', 'Authorization');
    fillField(dialog, 'Segredo', 'tok-123');
    clickIn(dialog, 'Criar conexão');

    expect(
      await screen.findByText('Conexão "Pagamentos" criada.'),
    ).toBeTruthy();
    expect(connections.creations).toEqual([
      {
        workspaceId: 'w-1',
        name: 'Pagamentos',
        type: 'http',
        destination: 'https://pagamentos.exemplo.com',
        capacity: 8,
        ratePerMinute: 120,
        idempotencyHeader: 'Idempotency-Key',
        authHeader: 'Authorization',
        secret: 'tok-123',
        idempotencyKey: expect.any(String),
      },
    ]);
    const row = (await screen.findByText('Pagamentos')).closest('tr');
    expect(within(row as HTMLElement).getByText('Configurado')).toBeTruthy();
    expect(document.body.textContent).not.toContain('tok-123');
    expect([...connections.secrets().values()]).toEqual(['tok-123']);
  });

  it('cria uma conexão de e-mail com o endereço para respostas e os domínios permitidos, sem os campos de HTTP', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();

    fireEvent.change(within(dialog).getByLabelText('Tipo'), {
      target: { value: 'email' },
    });
    fillField(dialog, 'Nome', 'Avisos');
    fillField(dialog, 'Endereço para respostas', 'respostas@exemplo.com');
    fillField(
      dialog,
      'Domínios de destinatário permitidos',
      'exemplo.com\nOutro.com.br',
    );

    expect(within(dialog).queryByLabelText('Segredo')).toBeNull();
    expect(within(dialog).queryByLabelText('Cabeçalho do segredo')).toBeNull();
    expect(
      within(dialog).queryByLabelText('Cabeçalho de idempotência'),
    ).toBeNull();
    clickIn(dialog, 'Criar conexão');

    expect(await screen.findByText('Conexão "Avisos" criada.')).toBeTruthy();
    expect(connections.creations).toEqual([
      {
        workspaceId: 'w-1',
        name: 'Avisos',
        type: 'email',
        destination: 'respostas@exemplo.com',
        capacity: 5,
        ratePerMinute: 60,
        allowedRecipientDomains: ['exemplo.com', 'Outro.com.br'],
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  it('mostra que o e-mail sai com o remetente da plataforma e que a lista vazia aceita qualquer destinatário', async () => {
    renderConnections();
    const dialog = await openCreation();

    fireEvent.change(within(dialog).getByLabelText('Tipo'), {
      target: { value: 'email' },
    });

    expect(
      within(dialog).getByText(
        'O endereço que recebe as respostas das mensagens. O e-mail sai sempre com o remetente da plataforma.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog).getByText(
        'Um domínio por linha, até 20, como exemplo.com; subdomínios não entram. Vazio aceita qualquer destinatário.',
      ),
    ).toBeTruthy();
    expect(within(dialog).queryByLabelText('Endereço do remetente')).toBeNull();
  });

  it('salva também pelo Enter do formulário', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');

    fireEvent.submit(dialog.querySelector('form') as HTMLFormElement);

    expect(
      await screen.findByText('Conexão "Pagamentos" criada.'),
    ).toBeTruthy();
    expect(connections.creations).toHaveLength(1);
  });

  it('aponta o que falta antes de perguntar ao serviço e tira o aviso quando o campo é corrigido', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();

    clickIn(dialog, 'Criar conexão');

    expect(within(dialog).getByText('Informe o nome da conexão.')).toBeTruthy();
    expect(within(dialog).getByText('Informe a URL de destino.')).toBeTruthy();
    expect(
      within(dialog).getByLabelText('Nome').getAttribute('aria-invalid'),
    ).toBe('true');
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'Capacidade', '0');
    fillField(dialog, 'Chamadas por minuto', '601');
    expect(within(dialog).queryByText('Informe o nome da conexão.')).toBeNull();
    expect(
      within(dialog).getByText('A capacidade vai de 1 a 100.'),
    ).toBeTruthy();
    expect(
      within(dialog).getByText('As chamadas por minuto vão de 1 a 600.'),
    ).toBeTruthy();
    expect(connections.creations).toHaveLength(0);
  });

  it('recusa mais de 20 domínios permitidos antes de perguntar ao serviço', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();
    fireEvent.change(within(dialog).getByLabelText('Tipo'), {
      target: { value: 'email' },
    });
    fillField(dialog, 'Nome', 'Avisos');
    fillField(dialog, 'Endereço para respostas', 'respostas@exemplo.com');
    const tooMany = Array.from({ length: 21 }, (_, i) => `d${i}.exemplo.com`);
    fillField(
      dialog,
      'Domínios de destinatário permitidos',
      tooMany.join('\n'),
    );

    clickIn(dialog, 'Criar conexão');

    expect(
      within(dialog).getByText('Informe no máximo 20 domínios.'),
    ).toBeTruthy();
    expect(connections.creations).toHaveLength(0);
  });

  it('aponta o segredo que falta quando há cabeçalho do segredo, e o cabeçalho que falta quando há segredo', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');

    fillField(dialog, 'Cabeçalho do segredo', 'Authorization');
    clickIn(dialog, 'Criar conexão');
    expect(
      within(dialog).getByText('Informe o segredo que o cabeçalho vai levar.'),
    ).toBeTruthy();
    fillField(dialog, 'Cabeçalho do segredo', '');
    fillField(dialog, 'Segredo', 'tok');

    expect(
      within(dialog).getByText(
        'Informe o nome do cabeçalho que vai levar o segredo.',
      ),
    ).toBeTruthy();
    expect(connections.creations).toHaveLength(0);
  });

  it('repete a chave quando a pessoa envia de novo depois da falha', async () => {
    const api = fakeConnectionApi();
    api.failNext('createConnection', {
      ok: false,
      error: { kind: 'server', message: 'Falhou.' },
    });
    renderConnections({ connections: api });
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');
    fillField(dialog, 'URL de destino', 'https://pagamentos.exemplo.com');

    clickIn(dialog, 'Criar conexão');
    await within(dialog).findByRole('alert');
    clickIn(dialog, 'Criar conexão');
    expect(
      await screen.findByText('Conexão "Pagamentos" criada.'),
    ).toBeTruthy();

    const [first, retry] = api.creations.map((item) => item.idempotencyKey);
    expect(retry).toBe(first);
  });

  it('cancelar não grava nada', async () => {
    const { connections } = renderConnections();
    const dialog = await openCreation();
    fillField(dialog, 'Nome', 'Pagamentos');

    clickIn(dialog, 'Cancelar');

    expect(connections.creations).toHaveLength(0);
  });
});
