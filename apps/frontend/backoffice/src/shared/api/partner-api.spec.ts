import { apiResponse, clientAnswering } from './api-test-kit';
import { createPartnerApi } from './partner-api';
import { partnerErrorMessage } from './partner-errors';

const WORKSPACE = { workspaceId: 'ws 1' };
const WRITING = { ...WORKSPACE, idempotencyKey: 'k-1' };

const PARTNER_BODY = {
  partnerId: 'partner-1',
  workspaceId: 'ws 1',
  type: 'entity',
  name: 'Papelaria Aurora',
  description: 'Fornecedora de papel',
  extensionElements: { cnpj: '00.000.000/0001-00', filiais: [1, null] },
  createdAt: '2026-12-25T12:00:00Z',
  updatedAt: '2026-12-25T12:00:00Z',
  revision: 2,
};

describe('createPartnerApi', () => {
  it('lê os parceiros do espaço pelo BFF, com a descrição e as extensões', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [PARTNER_BODY] } }),
    );

    const result = await createPartnerApi(client).listPartners(WORKSPACE);

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/ws%201/partners',
    });
    expect(result).toEqual({
      ok: true,
      value: { items: [PARTNER_BODY], nextCursor: null },
    });
  });

  it('pede só os parceiros de um tipo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [] } }),
    );

    await createPartnerApi(client).listPartners({ ...WORKSPACE, type: 'role' });

    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/ws%201/partners?type=role',
    );
  });

  it('lê a descrição que falta como nula', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { items: [{ ...PARTNER_BODY, description: null }] },
      }),
    );

    const result = await createPartnerApi(client).listPartners(WORKSPACE);

    expect(result).toMatchObject({
      ok: true,
      value: { items: [{ description: null }] },
    });
  });

  it.each([
    ['um corpo que não é objeto', 'parceiros'],
    ['uma lista que não veio', {}],
    ['um item que não é objeto', { items: ['partner-1'] }],
    ['um tipo desconhecido', { items: [{ ...PARTNER_BODY, type: 'pessoa' }] }],
    ['um parceiro sem id', { items: [{ ...PARTNER_BODY, partnerId: '' }] }],
    [
      'um parceiro sem espaço',
      { items: [{ ...PARTNER_BODY, workspaceId: 1 }] },
    ],
    ['um parceiro sem nome', { items: [{ ...PARTNER_BODY, name: ' ' }] }],
    [
      'extensões que não são um objeto',
      { items: [{ ...PARTNER_BODY, extensionElements: [] }] },
    ],
    ['uma criação sem data', { items: [{ ...PARTNER_BODY, createdAt: '' }] }],
    ['uma alteração sem data', { items: [{ ...PARTNER_BODY, updatedAt: 1 }] }],
    ['uma revisão inválida', { items: [{ ...PARTNER_BODY, revision: -1 }] }],
  ])('trata como resposta inesperada %s', async (_case, body) => {
    const { client } = clientAnswering(() => apiResponse({ body }));

    const result = await createPartnerApi(client).listPartners(WORKSPACE);

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('lê um parceiro com os processos que o usam', async () => {
    const usedBy = [{ processId: 'process-1', name: 'Comprar', versions: [1] }];
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { ...PARTNER_BODY, usedBy } }),
    );

    const result = await createPartnerApi(client).readPartner({
      ...WORKSPACE,
      partnerId: 'partner/1',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/ws%201/partners/partner%2F1',
    });
    expect(result).toEqual({ ok: true, value: { ...PARTNER_BODY, usedBy } });
  });

  it.each([
    ['um corpo que não é um parceiro', {}],
    ['o uso que não veio', PARTNER_BODY],
    ['um uso que não é objeto', { ...PARTNER_BODY, usedBy: ['process-1'] }],
    [
      'um processo sem nome',
      { ...PARTNER_BODY, usedBy: [{ processId: 'process-1', versions: [1] }] },
    ],
    [
      'um processo sem id',
      { ...PARTNER_BODY, usedBy: [{ name: 'Comprar', versions: [1] }] },
    ],
    [
      'uma versão que não é número',
      {
        ...PARTNER_BODY,
        usedBy: [{ processId: 'process-1', name: 'Comprar', versions: ['1'] }],
      },
    ],
  ])(
    'na leitura de um parceiro, trata como resposta inesperada %s',
    async (_case, body) => {
      const { client } = clientAnswering(() => apiResponse({ body }));

      const result = await createPartnerApi(client).readPartner({
        ...WORKSPACE,
        partnerId: 'partner-1',
      });

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    },
  );

  it('cria o parceiro com o tipo, o nome e a descrição', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 201, body: PARTNER_BODY }),
    );

    const result = await createPartnerApi(client).createPartner({
      ...WRITING,
      type: 'entity',
      name: 'Papelaria Aurora',
      description: 'Fornecedora de papel',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/ws%201/partners',
      body: {
        type: 'entity',
        name: 'Papelaria Aurora',
        description: 'Fornecedora de papel',
      },
    });
    expect(result).toEqual({ ok: true, value: PARTNER_BODY });
  });

  it('não manda a descrição que não foi preenchida', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 201, body: PARTNER_BODY }),
    );

    await createPartnerApi(client).createPartner({
      ...WRITING,
      type: 'role',
      name: 'Banco',
    });

    expect(lastSent().body).toEqual({ type: 'role', name: 'Banco' });
  });

  it('altera o nome e a descrição com a revisão lida, sem mandar o tipo nem as extensões', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: PARTNER_BODY }),
    );

    await createPartnerApi(client).changePartner({
      ...WRITING,
      partnerId: 'partner/1',
      revision: 2,
      name: 'Aurora Papéis',
      description: '',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'PATCH',
      url: '/panel-api/v1/workspaces/ws%201/partners/partner%2F1',
      headers: { 'if-match': '"2"' },
    });
    expect(sent.body).toEqual({ name: 'Aurora Papéis', description: '' });
  });

  it('remove o parceiro com a revisão lida, sem corpo na resposta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 204 }),
    );

    const result = await createPartnerApi(client).removePartner({
      ...WRITING,
      partnerId: 'partner-1',
      revision: 2,
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: '/panel-api/v1/workspaces/ws%201/partners/partner-1',
      headers: { 'if-match': '"2"' },
    });
    expect(result).toEqual({ ok: true, value: undefined });
  });

  it('devolve o nome repetido com o texto do painel', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'conflict', message: 'texto do serviço' } },
      }),
    );

    const result = await createPartnerApi(client).createPartner({
      ...WRITING,
      type: 'entity',
      name: 'Papelaria Aurora',
    });

    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(partnerErrorMessage(result.error)).toBe(
        'Já existe um parceiro do mesmo tipo com esse nome neste espaço.',
      );
    }
  });
});
