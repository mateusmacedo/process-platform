import { fireEvent, screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  FAKE_MESSAGE,
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import { runRefusal } from '@/shared/api/run-api-fake-rules';
import type { RunData } from '@/shared/api/run-contract';

import { payloadOfText } from '../document-payload';
import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import { ORDER_ITEM } from '../model/declarations-test-kit';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { STRUCTURED_ITEM } from '../model/structured-payload-test-kit';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DECLARATIONS: Declarations = {
  ...EMPTY_DECLARATIONS,
  itemDefinitions: [ORDER_ITEM],
  messages: [
    { id: 'm-pedido', name: FAKE_MESSAGE, itemRef: ORDER_ITEM.id },
    { id: 'm-aviso', name: 'aviso' },
  ],
  correlationProperties: [
    {
      id: 'p-valor',
      name: 'Valor',
      type: 'number',
      retrievalExpressions: [
        { id: 'x-1', messageRef: 'm-pedido', messagePath: 'mensagem.valor' },
      ],
    },
  ],
  correlationKeys: [
    { id: 'k-valor', name: 'Valor', correlationPropertyRefs: ['p-valor'] },
  ],
  correlationSubscriptions: [
    {
      id: 'a-valor',
      correlationKeyRef: 'k-valor',
      bindings: [
        { correlationPropertyRef: 'p-valor', dataPath: 'etapas.pedido.valor' },
      ],
    },
  ],
};

/** As definições do exemplo com um objeto e uma lista de objetos na carga do pedido. */
const STRUCTURED: Declarations = {
  ...DECLARATIONS,
  itemDefinitions: [STRUCTURED_ITEM],
  messages: [
    { id: 'm-pedido', name: FAKE_MESSAGE, itemRef: STRUCTURED_ITEM.id },
  ],
};

function drawingWith(declarations: Declarations) {
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'receive',
          type: 'receive-task',
          data: { label: 'Receber o pedido', messageRef: 'm-pedido' },
        }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'receive' }),
        link({ source: 'receive', target: 'end' }),
      ],
    },
    declarations,
  });
  return payloadOfText(text) ?? {};
}

const STEP = { step: 'receive' };
const OWN = fakeMessageSubscription(STEP);
const ON_BOUNDARY = fakeMessageSubscription({
  ...STEP,
  messageName: 'aviso',
  exception: { id: 'x-1', name: 'Aviso', interrupting: false },
});
const REGISTER_ORDER = { name: `Registrar mensagem ${FAKE_MESSAGE}` };
const CONFIRM = { name: 'Registrar mensagem' };
const DONE = /Mensagem registrada\. A etapa segue/;

function waitingRun(overrides: Partial<RunData> = {}): RunData {
  return fakeRun({
    activations: [fakeMessageActivation(STEP)],
    messageSubscriptions: [OWN],
    ...overrides,
  });
}

interface OpenStepOptions {
  readonly permissions?: readonly string[];
  readonly declarations?: Declarations;
}

async function openStep(
  run: RunData,
  { permissions, declarations = DECLARATIONS }: OpenStepOptions = {},
) {
  const document = drawingWith(declarations);
  const runs = fakeRunApi([run]);
  renderRunScreen({
    runs,
    permissions,
    processes: fakeProcessApi([
      { id: 'p-1', name: 'Compras', versions: [{ document }] },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
  fireEvent.click(
    await screen.findByRole('group', {
      name: /Receber o pedido, etapa atual$/,
    }),
  );
  const section = await screen.findByRole('region', { name: 'Mensagem' });
  return { runs, section };
}

async function openDialog(section: HTMLElement, button: { name: string }) {
  fireEvent.click(within(section).getByRole('button', button));
  return screen.findByRole('dialog', CONFIRM);
}

function fill(dialog: HTMLElement, label: string, value: string) {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

const confirmIn = (dialog: HTMLElement) =>
  within(dialog).getByRole('button', CONFIRM);

describe('RunDiagram: etapa que espera uma mensagem', () => {
  it('registra a mensagem com os dados da estrutura dela, no tipo de cada campo', async () => {
    const { runs, section } = await openStep(waitingRun());

    expect(
      within(section).getByText(`Aguarda a mensagem "${FAKE_MESSAGE}".`),
    ).toBeTruthy();
    const dialog = await openDialog(section, REGISTER_ORDER);
    expect(confirmIn(dialog).hasAttribute('disabled')).toBe(true);
    fill(dialog, 'Motivo (obrigatório)', 'novo');
    fill(dialog, 'valor', '7.5');
    fireEvent.click(confirmIn(dialog));

    expect(await screen.findByText(DONE)).toBeTruthy();
    expect(runs.messages).toMatchObject([
      {
        workspaceId: expect.any(String),
        runId: 'run-1',
        activationId: 'token-4',
        messageName: FAKE_MESSAGE,
        values: { motivo: 'novo', valor: 7.5, urgente: false },
      },
    ]);
  });

  it('monta o objeto e a lista de objetos e cobra o obrigatório de dentro do que foi preenchido', async () => {
    const { runs, section } = await openStep(waitingRun(), {
      declarations: STRUCTURED,
    });

    const dialog = await openDialog(section, REGISTER_ORDER);
    fill(dialog, 'Motivo (obrigatório)', 'novo');
    fill(dialog, 'Cidade', 'Recife');
    expect(confirmIn(dialog).hasAttribute('disabled')).toBe(true);
    fill(dialog, 'Nome (obrigatório)', 'Ana');
    const items = within(dialog).getByRole('group', { name: 'Itens' });
    fireEvent.click(
      within(items).getByRole('button', { name: 'Acrescentar item' }),
    );
    fill(items, 'Produto (obrigatório)', 'Caixa');
    fill(items, 'Quantidade', '2');
    fireEvent.click(confirmIn(dialog));

    expect(await screen.findByText(DONE)).toBeTruthy();
    expect(runs.messages[0].values).toEqual({
      motivo: 'novo',
      cliente: { nome: 'Ana', vip: false, endereco: { cidade: 'Recife' } },
      itens: [{ produto: 'Caixa', quantidade: 2 }],
    });
  });

  it('mostra a mensagem da borda e a registra sem dados quando ela não tem estrutura', async () => {
    const { runs, section } = await openStep(
      waitingRun({ messageSubscriptions: [OWN, ON_BOUNDARY] }),
    );

    expect(
      within(section).getByText(
        'Aguarda a mensagem "aviso" pela borda "Aviso", sem interromper a atividade.',
      ),
    ).toBeTruthy();
    const dialog = await openDialog(section, {
      name: 'Registrar mensagem aviso',
    });
    expect(
      within(dialog).getByText('Esta mensagem não leva dados.'),
    ).toBeTruthy();
    expect(dialog.textContent).toContain('pela borda Aviso');
    fireEvent.click(confirmIn(dialog));

    expect(await screen.findByText(DONE)).toBeTruthy();
    expect(runs.messages[0].messageName).toBe('aviso');
    expect(runs.messages[0].values).toBeUndefined();
  });

  it('diz a borda sem nome e fecha sem registrar', async () => {
    const { runs, section } = await openStep(
      waitingRun({
        messageSubscriptions: [
          {
            ...ON_BOUNDARY,
            exception: { id: 'x-1', name: '', interrupting: true },
          },
        ],
      }),
    );

    const dialog = await openDialog(section, {
      name: 'Registrar mensagem aviso',
    });
    expect(dialog.textContent).toContain('pela borda sem nome');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    expect(runs.messages).toEqual([]);
  });

  it('com a chave calculada pelos dados, mostra todas as esperas que a mensagem alcança', async () => {
    const { section } = await openStep(
      waitingRun({
        messageSubscriptions: [
          OWN,
          fakeMessageSubscription({
            activationId: 'token-5',
            step: 'charge',
            stepName: 'Cobrar',
          }),
        ],
        correlationKeys: [
          { key: 'k-valor', values: { 'p-valor': 10 }, missing: [] },
        ],
      }),
    );

    expect(
      within(section).getByText(
        'Pelos dados do processo, a mesma mensagem chega também a: Cobrar. Registrada nesta tela, ela vai só a esta espera.',
      ),
    ).toBeTruthy();
  });

  it('com a chave calculada e uma espera só, diz que nesta execução ela chega só a ela', async () => {
    const { section } = await openStep(
      waitingRun({
        correlationKeys: [
          { key: 'k-valor', values: { 'p-valor': 10 }, missing: [] },
        ],
      }),
    );

    expect(
      within(section).getByText(/nesta execução, só a esta\./),
    ).toBeTruthy();
  });

  it('sem executions:manage, mostra a espera e não oferece o registro', async () => {
    const { section } = await openStep(waitingRun(), {
      permissions: ['executions:read'],
    });

    expect(within(section).getByText(/Aguarda a mensagem/)).toBeTruthy();
    expect(within(section).queryByRole('button')).toBeNull();
  });

  it.each([
    ['paused', 1],
    ['cancelling', 0],
  ] as const)(
    'com a execução %s, oferece %i registro',
    async (lifecycle, count) => {
      const { section } = await openStep(waitingRun({ lifecycle }));

      expect(within(section).queryAllByRole('button')).toHaveLength(count);
    },
  );

  it('a recusa fica na janela, e tentar de novo repete a chave do mesmo pedido', async () => {
    const { runs, section } = await openStep(waitingRun());
    const dialog = await openDialog(section, REGISTER_ORDER);
    fill(dialog, 'Motivo (obrigatório)', 'novo');
    runs.failNext(
      'sendMessage',
      runRefusal({ status: 409, code: 'activation_not_waiting' }),
    );

    fireEvent.click(confirmIn(dialog));
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'A etapa não espera mais esta mensagem. Atualize a tela para ver a situação atual.',
    );
    expect(screen.queryByText(DONE)).toBeNull();
    runs.failNext('sendMessage', runRefusal({ status: 409, code: 'conflict' }));
    fireEvent.click(confirmIn(dialog));
    await within(dialog).findByText(/Outro pedido mudava esta execução/);
    fill(dialog, 'Motivo (obrigatório)', 'outro');
    fireEvent.click(confirmIn(dialog));
    await screen.findByText(DONE);

    const keys = runs.messages.map((message) => message.idempotencyKey);
    expect(keys[1]).toBe(keys[0]);
    expect(keys[2]).not.toBe(keys[0]);
  });
});
