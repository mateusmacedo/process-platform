import { apiResponse, clientAnswering } from './api-test-kit';
import { type CardDetailsApi, createCardDetailsApi } from './card-details-api';

const CARD_BODY = {
  id: 'k-1',
  columnId: 'c-1',
  title: 'Comprar papel',
  typeId: 't-1',
  revision: 6,
};

const ON_CARD = { workspaceId: 'w-1', cardId: 'k-1' };
const COMMAND = { idempotencyKey: 'key-1', revision: 5 };
const CARD_URL = '/panel-api/v1/workspaces/w-1/cards/k-1';

function setup(
  answer: () => Response = () => apiResponse({ body: CARD_BODY }),
) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createCardDetailsApi(answering.client) };
}

interface Sent {
  readonly method: string;
  readonly path: string;
  readonly body?: unknown;
}

type Invoke = (api: CardDetailsApi) => Promise<unknown>;

const COMMANDS: ReadonlyArray<readonly [string, Invoke, Sent]> = [
  [
    'escolhe o tipo com os valores dos campos',
    (api) =>
      api.chooseCardType({
        ...ON_CARD,
        ...COMMAND,
        typeId: 't-1',
        fields: { valor: 10, urgente: null },
      }),
    {
      method: 'PUT',
      path: '/type',
      body: { typeId: 't-1', fields: { valor: 10, urgente: null } },
    },
  ],
  [
    'volta o cartão ao tipo padrão',
    (api) => api.chooseCardType({ ...ON_CARD, ...COMMAND, typeId: null }),
    { method: 'DELETE', path: '/type' },
  ],
  [
    'põe a etiqueta no cartão',
    (api) =>
      api.chooseCardLabel({
        ...ON_CARD,
        ...COMMAND,
        labelId: 'l/1',
        on: true,
      }),
    { method: 'PUT', path: '/labels/l%2F1' },
  ],
  [
    'tira a etiqueta do cartão',
    (api) =>
      api.chooseCardLabel({
        ...ON_CARD,
        ...COMMAND,
        labelId: 'l-1',
        on: false,
      }),
    { method: 'DELETE', path: '/labels/l-1' },
  ],
  [
    'escolhe o prazo',
    (api) => api.chooseDue({ ...ON_CARD, ...COMMAND, date: '2026-12-10' }),
    { method: 'PUT', path: '/due', body: { date: '2026-12-10' } },
  ],
  [
    'tira o prazo',
    (api) => api.chooseDue({ ...ON_CARD, ...COMMAND, date: null }),
    { method: 'DELETE', path: '/due' },
  ],
  [
    'marca o prazo como cumprido',
    (api) => api.completeDue({ ...ON_CARD, ...COMMAND, done: true }),
    { method: 'POST', path: '/due/complete' },
  ],
  [
    'reabre o prazo',
    (api) => api.completeDue({ ...ON_CARD, ...COMMAND, done: false }),
    { method: 'POST', path: '/due/reopen' },
  ],
  [
    'escolhe o responsável',
    (api) => api.chooseAssignee({ ...ON_CARD, ...COMMAND, personId: 'p-1' }),
    { method: 'PUT', path: '/assignee', body: { personId: 'p-1' } },
  ],
  [
    'tira o responsável',
    (api) => api.chooseAssignee({ ...ON_CARD, ...COMMAND, personId: null }),
    { method: 'DELETE', path: '/assignee' },
  ],
  [
    'acrescenta um item ao checklist',
    (api) => api.addChecklistItem({ ...ON_CARD, ...COMMAND, text: 'Cotar' }),
    { method: 'POST', path: '/checklist', body: { text: 'Cotar' } },
  ],
  [
    'marca o item do checklist',
    (api) =>
      api.checkChecklistItem({
        ...ON_CARD,
        ...COMMAND,
        itemId: 'i-1',
        done: true,
      }),
    { method: 'POST', path: '/checklist/i-1/check' },
  ],
  [
    'desmarca o item do checklist',
    (api) =>
      api.checkChecklistItem({
        ...ON_CARD,
        ...COMMAND,
        itemId: 'i-1',
        done: false,
      }),
    { method: 'POST', path: '/checklist/i-1/uncheck' },
  ],
  [
    'remove o item do checklist',
    (api) => api.removeChecklistItem({ ...ON_CARD, ...COMMAND, itemId: 'i-1' }),
    { method: 'DELETE', path: '/checklist/i-1' },
  ],
  [
    'converte o item do checklist em cartão filho',
    (api) =>
      api.convertChecklistItem({ ...ON_CARD, ...COMMAND, itemId: 'i-1' }),
    { method: 'POST', path: '/checklist/i-1/convert' },
  ],
];

describe('createCardDetailsApi', () => {
  it.each(COMMANDS)(
    '%s, com a chave da intenção e a revisão, e lê o cartão da resposta',
    async (_name, invoke, sent) => {
      const { api, lastSent } = setup();

      const result = await invoke(api);

      expect(lastSent()).toMatchObject({
        method: sent.method,
        url: `${CARD_URL}${sent.path}`,
        body: sent.body,
      });
      expect(lastSent().headers).toMatchObject({
        'idempotency-key': 'key-1',
        'if-match': '"5"',
      });
      expect(result).toMatchObject({
        ok: true,
        value: { id: 'k-1', title: 'Comprar papel', revision: 6 },
      });
    },
  );

  it.each(COMMANDS)(
    '%s: com o corpo fora do contrato, devolve unexpected',
    async (_name, invoke) => {
      const { api } = setup(() => apiResponse({ body: { id: 'k-1' } }));

      const result = await invoke(api);

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    },
  );

  it('devolve o 422 dos campos do tipo com o code e os campos recusados', async () => {
    const { api } = setup(() =>
      apiResponse({
        status: 422,
        body: {
          error: {
            code: 'invalid_card_fields',
            message: 'Campos inválidos.',
            fields: [{ name: 'valor', message: 'obrigatório' }],
          },
        },
      }),
    );

    const result = await api.chooseCardType({
      ...ON_CARD,
      ...COMMAND,
      typeId: 't-1',
    });

    expect(result).toMatchObject({
      ok: false,
      error: {
        kind: 'invalid',
        status: 422,
        problem: {
          type: 'invalid_card_fields',
          fields: [{ name: 'valor', message: 'obrigatório' }],
        },
      },
    });
  });

  it('manda a revisão só quando o comando a leva', async () => {
    const { api, lastSent } = setup();

    await api.chooseDue({ ...ON_CARD, idempotencyKey: 'key-2', date: null });

    expect(lastSent().headers).not.toHaveProperty('if-match');
  });
});
