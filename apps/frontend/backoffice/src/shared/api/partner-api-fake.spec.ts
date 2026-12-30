import { failed } from './api-result';
import { fakePartner, fakePartnerApi } from './partner-api-fake';

const AURORA = fakePartner({
  partnerId: 'p-1',
  extensionElements: { cnpj: '00.000.000/0001-00' },
});
const BANK = fakePartner({ partnerId: 'p-2', type: 'role', name: 'Banco' });
const WORKSPACE = { workspaceId: 'w-1' };
const WRITING = { ...WORKSPACE, idempotencyKey: 'k-1' };

describe('fakePartnerApi', () => {
  it('lista os parceiros do espaço, todos ou só os de um tipo', async () => {
    const elsewhere = fakePartner({ partnerId: 'p-3', workspaceId: 'w-2' });
    const api = fakePartnerApi([AURORA, BANK, elsewhere]);

    const all = await api.listPartners(WORKSPACE);
    const roles = await api.listPartners({ ...WORKSPACE, type: 'role' });

    expect(all).toMatchObject({ value: { items: [AURORA, BANK] } });
    expect(roles).toMatchObject({ value: { items: [BANK] } });
  });

  it('cria com id próprio e na primeira revisão, e guarda o pedido', async () => {
    const api = fakePartnerApi([AURORA]);
    const creation = {
      ...WRITING,
      type: 'role',
      name: 'Banco',
      description: 'Paga',
    } as const;

    const result = await api.createPartner(creation);

    expect(result).toMatchObject({
      ok: true,
      value: { partnerId: 'partner-2', description: 'Paga', revision: 1 },
    });
    expect(api.creations).toEqual([creation]);
    expect(api.partners()).toHaveLength(2);
  });

  it('recusa o nome repetido no mesmo tipo e o aceita no outro', async () => {
    const api = fakePartnerApi([AURORA]);
    const name = ' papelaria AURORA ';

    const same = await api.createPartner({
      ...WRITING,
      type: 'entity',
      name,
    });
    const other = await api.createPartner({ ...WRITING, type: 'role', name });

    expect(same).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'conflict' } },
    });
    expect(other.ok).toBe(true);
  });

  it('altera sobre a revisão lida, guarda as extensões e tira a descrição vazia', async () => {
    const api = fakePartnerApi([{ ...AURORA, description: 'Papel' }]);
    const change = {
      ...WRITING,
      partnerId: 'p-1',
      revision: 1,
      name: 'Aurora',
      description: '',
    };

    const changed = await api.changePartner(change);
    const stale = await api.changePartner({ ...change, description: 'Papel' });

    expect(changed).toMatchObject({
      value: {
        name: 'Aurora',
        description: null,
        extensionElements: { cnpj: '00.000.000/0001-00' },
        revision: 2,
      },
    });
    expect(stale).toMatchObject({
      error: { status: 412, problem: { type: 'precondition_failed' } },
    });
  });

  it('remove só na revisão lida e responde 404 ao que não existe', async () => {
    const api = fakePartnerApi([AURORA]);
    const removal = { ...WRITING, partnerId: 'p-1', revision: 1 };

    const stale = await api.removePartner({ ...removal, revision: 9 });
    const removed = await api.removePartner(removal);
    const missing = await api.removePartner(removal);

    expect(stale).toMatchObject({ error: { status: 412 } });
    expect(removed.ok).toBe(true);
    expect(missing).toMatchObject({ error: { status: 404 } });
    expect(api.partners()).toHaveLength(0);
    expect(api.removals).toHaveLength(3);
  });

  it('diz na leitura quem usa o parceiro e recusa remover o que está em uso', async () => {
    const api = fakePartnerApi([AURORA, BANK]);
    const uses = [{ processId: 'process-1', name: 'Comprar', versions: [1] }];
    api.markUsed('p-1', uses);

    const used = await api.readPartner({ ...WORKSPACE, partnerId: 'p-1' });
    const free = await api.readPartner({ ...WORKSPACE, partnerId: 'p-2' });
    const missing = await api.readPartner({ ...WORKSPACE, partnerId: 'p-9' });
    const removal = await api.removePartner({
      ...WRITING,
      partnerId: 'p-1',
      revision: 1,
    });

    expect(used).toMatchObject({ value: { name: AURORA.name, usedBy: uses } });
    expect(free).toMatchObject({ value: { usedBy: [] } });
    expect(missing).toMatchObject({ error: { status: 404 } });
    expect(removal).toMatchObject({
      error: { status: 409, problem: { type: 'partner_in_use' } },
    });
    expect(api.partners()).toHaveLength(2);
  });

  it('falha uma vez na operação pedida e volta ao normal', async () => {
    const api = fakePartnerApi([AURORA]);
    api.failNext('listPartners', failed({ kind: 'server', status: 500 }));

    expect((await api.listPartners(WORKSPACE)).ok).toBe(false);
    expect((await api.listPartners(WORKSPACE)).ok).toBe(true);
  });
});
