import { fakeConnection } from '@/shared/api/connection-api-fake';

import {
  changeOf,
  creationOf,
  draftOf,
  emptyDraft,
  withField,
} from './connection-draft';

describe('emptyDraft', () => {
  it('começa em HTTP, com a capacidade e as chamadas por minuto padrão e tudo o mais vazio', () => {
    expect(emptyDraft()).toEqual({
      name: '',
      type: 'http',
      destination: '',
      capacity: '5',
      ratePerMinute: '60',
      allowedRecipientDomains: '',
      idempotencyHeader: '',
      authHeader: '',
      secret: '',
    });
  });
});

describe('draftOf', () => {
  it('leva os valores da conexão e deixa o segredo vazio, mesmo com um segredo configurado', () => {
    const draft = draftOf(
      fakeConnection({
        idempotencyHeader: 'Idempotency-Key',
        authHeader: 'Authorization',
        secretConfigured: true,
      }),
    );

    expect(draft).toEqual({
      name: 'API de pedidos',
      type: 'http',
      destination: 'https://api.exemplo.com',
      capacity: '5',
      ratePerMinute: '60',
      allowedRecipientDomains: '',
      idempotencyHeader: 'Idempotency-Key',
      authHeader: 'Authorization',
      secret: '',
    });
  });

  it('põe os domínios dos destinatários um por linha e as chamadas por minuto como texto', () => {
    const draft = draftOf(
      fakeConnection({
        type: 'email',
        destination: 'respostas@exemplo.com',
        ratePerMinute: 120,
        allowedRecipientDomains: ['exemplo.com', 'outro.com.br'],
      }),
    );

    expect(draft.ratePerMinute).toBe('120');
    expect(draft.allowedRecipientDomains).toBe('exemplo.com\noutro.com.br');
  });

  it('mostra o cabeçalho que a conexão não tem como campo vazio', () => {
    const draft = draftOf(fakeConnection());

    expect(draft.idempotencyHeader).toBe('');
    expect(draft.authHeader).toBe('');
  });
});

describe('withField', () => {
  it('troca só o campo dado', () => {
    const draft = withField({
      draft: emptyDraft(),
      field: 'name',
      value: 'API',
    });

    expect(draft).toEqual({ ...emptyDraft(), name: 'API' });
  });

  it('troca o tipo por um tipo conhecido e ignora um desconhecido', () => {
    const email = withField({
      draft: emptyDraft(),
      field: 'type',
      value: 'email',
    });
    const unknown = withField({ draft: email, field: 'type', value: 'ftp' });

    expect(email.type).toBe('email');
    expect(unknown).toBe(email);
  });
});

describe('creationOf', () => {
  it('apara o texto e leva os cabeçalhos e o segredo de uma conexão HTTP', () => {
    const creation = creationOf({
      workspaceId: 'w-1',
      draft: {
        name: ' API de pedidos ',
        type: 'http',
        destination: ' https://api.exemplo.com ',
        capacity: '8',
        ratePerMinute: ' 90 ',
        allowedRecipientDomains: 'ignorado.com',
        idempotencyHeader: ' Idempotency-Key ',
        authHeader: 'Authorization',
        secret: ' tok ',
      },
    });

    expect(creation).toEqual({
      workspaceId: 'w-1',
      name: 'API de pedidos',
      type: 'http',
      destination: 'https://api.exemplo.com',
      capacity: 8,
      ratePerMinute: 90,
      idempotencyHeader: 'Idempotency-Key',
      authHeader: 'Authorization',
      secret: ' tok ',
    });
  });

  it('não envia o cabeçalho nem o segredo que ficaram vazios', () => {
    const creation = creationOf({
      workspaceId: 'w-1',
      draft: { ...emptyDraft(), name: 'API', destination: 'https://a.com' },
    });

    expect(creation.idempotencyHeader).toBeUndefined();
    expect(creation.authHeader).toBeUndefined();
    expect(creation.secret).toBeUndefined();
  });

  it('não envia os campos de HTTP numa conexão de e-mail, mesmo preenchidos antes de trocar o tipo', () => {
    const creation = creationOf({
      workspaceId: 'w-1',
      draft: {
        ...emptyDraft(),
        name: 'Avisos',
        type: 'email',
        destination: 'avisos@exemplo.com',
        idempotencyHeader: 'Idempotency-Key',
        authHeader: 'Authorization',
        secret: 'tok',
      },
    });

    expect(creation).toEqual({
      workspaceId: 'w-1',
      name: 'Avisos',
      type: 'email',
      destination: 'avisos@exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
      allowedRecipientDomains: [],
    });
  });

  it('leva os domínios dos destinatários de uma conexão de e-mail, um por separador, sem os vazios', () => {
    const creation = creationOf({
      workspaceId: 'w-1',
      draft: {
        ...emptyDraft(),
        name: 'Avisos',
        type: 'email',
        destination: 'respostas@exemplo.com',
        allowedRecipientDomains: ' exemplo.com,\n\noutro.com.br; mais.com ',
      },
    });

    expect(creation.allowedRecipientDomains).toEqual([
      'exemplo.com',
      'outro.com.br',
      'mais.com',
    ]);
  });
});

describe('changeOf', () => {
  const connection = fakeConnection({
    revision: 3,
    idempotencyHeader: 'Idempotency-Key',
    authHeader: 'Authorization',
    secretConfigured: true,
  });

  it('leva a revisão lida e não envia segredo quando o campo ficou vazio', () => {
    const change = changeOf({ connection, draft: draftOf(connection) });

    expect(change).toEqual({
      workspaceId: 'w-1',
      connectionId: 'conn-1',
      revision: 3,
      name: 'API de pedidos',
      destination: 'https://api.exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
      idempotencyHeader: 'Idempotency-Key',
      authHeader: 'Authorization',
      secret: undefined,
    });
  });

  it('envia o segredo novo quando a pessoa o digitou', () => {
    const change = changeOf({
      connection,
      draft: { ...draftOf(connection), secret: 'novo' },
    });

    expect(change.secret).toBe('novo');
  });

  it('envia texto vazio no cabeçalho que a pessoa apagou, para o serviço limpá-lo', () => {
    const change = changeOf({
      connection,
      draft: { ...draftOf(connection), idempotencyHeader: '  ' },
    });

    expect(change.idempotencyHeader).toBe('');
    expect(change.authHeader).toBe('Authorization');
    expect(change.secret).toBeUndefined();
  });

  it('tira o segredo, com o cabeçalho dele, quando a pessoa apaga o cabeçalho e deixa o segredo vazio', () => {
    const change = changeOf({
      connection,
      draft: { ...draftOf(connection), authHeader: '' },
    });

    expect(change.authHeader).toBe('');
    expect(change.secret).toBe('');
  });

  it('não pede para tirar o segredo de uma conexão que não tem um', () => {
    const without = fakeConnection({ revision: 3 });

    const change = changeOf({ connection: without, draft: draftOf(without) });

    expect(change.authHeader).toBe('');
    expect(change.secret).toBeUndefined();
  });

  it('numa conexão de e-mail, envia o nome, o destino, a capacidade, as chamadas por minuto e os domínios, sem os campos de HTTP', () => {
    const email = fakeConnection({
      type: 'email',
      destination: 'avisos@exemplo.com',
      allowedRecipientDomains: ['exemplo.com'],
    });

    const change = changeOf({ connection: email, draft: draftOf(email) });

    expect(change).toEqual({
      workspaceId: 'w-1',
      connectionId: 'conn-1',
      revision: 1,
      name: 'API de pedidos',
      destination: 'avisos@exemplo.com',
      capacity: 5,
      ratePerMinute: 60,
      allowedRecipientDomains: ['exemplo.com'],
    });
  });

  it('numa conexão de e-mail, a lista de domínios apagada vai vazia, para o serviço aceitar qualquer destinatário', () => {
    const email = fakeConnection({
      type: 'email',
      destination: 'avisos@exemplo.com',
      allowedRecipientDomains: ['exemplo.com'],
    });

    const change = changeOf({
      connection: email,
      draft: { ...draftOf(email), allowedRecipientDomains: '  ' },
    });

    expect(change.allowedRecipientDomains).toEqual([]);
  });

  it('leva as chamadas por minuto digitadas', () => {
    const change = changeOf({
      connection,
      draft: { ...draftOf(connection), ratePerMinute: '300' },
    });

    expect(change.ratePerMinute).toBe(300);
  });
});
