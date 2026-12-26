import { fireEvent, render, screen, within } from '@testing-library/react';
import type { SimulationResult } from '@/shared/api/process-simulation-contract';
import type { Declarations } from './model/declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from './model/declarations-test-kit';
import { DOCUMENT_VERSION, type ProcessDocument } from './model/document';
import { serializeDocument } from './model/draft';
import { block, link } from './model/test-graph';
import { mockReactFlow } from './react-flow-test-setup';
import { SimulationRun } from './simulation-run';
import { openStep, resultOf } from './simulation-test-kit';

mockReactFlow();

const document: ProcessDocument = {
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({
        id: 'review',
        type: 'task',
        data: {
          label: 'Revisar',
          fields: [
            { id: 'f1', label: 'Parecer', type: 'text', required: true },
          ],
        },
      }),
      block({ id: 'ok', type: 'end', data: { label: 'Aprovado' } }),
    ],
    edges: [
      link({ source: 'start', target: 'review' }),
      link({ source: 'review', target: 'ok' }),
    ],
  },
};

const REVIEW_OPENED: SimulationResult = resultOf({
  trail: [
    { type: 'process-started' },
    {
      type: 'step-opened',
      step: 'review',
      token: 't-review',
      kind: 'task',
      name: 'Revisar',
      waiting: 'person',
    },
  ],
  open: [openStep({ token: 't-review', step: 'review', name: 'Revisar' })],
  states: new Map([
    ['start', 'done'],
    ['review', 'active'],
  ]),
});

const FINISHED: SimulationResult = resultOf({
  status: 'completed',
  applied: 1,
  outcome: { kind: 'completed', label: 'Concluído' },
  trail: [
    ...REVIEW_OPENED.trail,
    {
      type: 'step-resolved',
      step: 'review',
      name: 'Revisar',
      by: 'person',
      exits: [],
      entries: [{ label: 'Parecer', text: 'Tudo certo' }],
      note: null,
    },
    {
      type: 'process-finished',
      outcome: { kind: 'completed', label: 'Concluído' },
    },
  ],
  states: new Map([
    ['start', 'done'],
    ['review', 'done'],
    ['ok', 'done'],
  ]),
});

function renderRun(result: SimulationResult) {
  render(
    <SimulationRun
      documentText={serializeDocument(document)}
      result={result}
      busy={false}
      onAct={vi.fn()}
    />,
  );
}

function stepIndex(): Promise<HTMLElement> {
  return screen.findByRole('complementary', { name: 'Etapas da execução' });
}

describe('SimulationRun', () => {
  it('lista no índice do diagrama as etapas por onde a simulação passou, com o estado de cada uma', async () => {
    renderRun(REVIEW_OPENED);

    const index = await stepIndex();

    expect(within(index).getByRole('button', { name: 'Início' })).toBeTruthy();
    expect(within(index).getByRole('button', { name: 'Revisar' })).toBeTruthy();
    expect(within(index).getByText('Concluída')).toBeTruthy();
    expect(within(index).getByText('Etapa atual')).toBeTruthy();
    expect(
      within(index).queryByRole('button', { name: 'Aprovado' }),
    ).toBeNull();
    expect(
      within(index).queryByText(
        'A execução ainda não passou por nenhuma etapa.',
      ),
    ).toBeNull();
  });

  it('abre o bloco da etapa do índice com os dados e os registros da trilha', async () => {
    renderRun(FINISHED);

    fireEvent.click(
      within(await stepIndex()).getByRole('button', { name: 'Revisar' }),
    );

    const panel = await screen.findByRole('complementary', { name: 'Revisar' });
    const data = within(panel).getByRole('region', { name: 'Dados da etapa' });
    expect(within(data).getByText('Parecer')).toBeTruthy();
    expect(within(data).getByText('Tudo certo')).toBeTruthy();
    const records = within(panel).getByRole('region', { name: 'Registros' });
    expect(within(records).getByText('Concluída')).toBeTruthy();
  });

  it('com a simulação ainda sem passar por etapa, o índice diz que não há etapa', async () => {
    renderRun(resultOf());

    expect(
      within(await stepIndex()).getByText(
        'A execução ainda não passou por nenhuma etapa.',
      ),
    ).toBeTruthy();
  });
});

describe('SimulationRun: prazo de atendimento da tarefa humana', () => {
  const DUE = { amount: 2, unit: 'days' } as const;

  function timedDocument(
    data: ProcessDocument['graph']['nodes'][number]['data'],
  ) {
    return serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'start', type: 'start', data: { label: 'Início' } }),
          block({ id: 'fill', type: 'human-task', data }),
          block({ id: 'ok', type: 'end', data: { label: 'Fim' } }),
        ],
        edges: [
          link({ source: 'start', target: 'fill' }),
          link({ source: 'fill', target: 'ok' }),
        ],
      },
    });
  }

  function renderTimed(documentText: string) {
    render(
      <SimulationRun
        documentText={documentText}
        result={resultOf({
          open: [
            openStep({
              token: 't-fill',
              step: 'fill',
              kind: 'human-task',
              name: 'Preencher',
              times: {
                dueIn: DUE,
                deadline: null,
                duration: null,
                until: null,
              },
            }),
          ],
          states: new Map([
            ['start', 'done'],
            ['fill', 'active'],
          ]),
        })}
        busy={false}
        onAct={vi.fn()}
      />,
    );
  }

  it('oferece o prazo vencido quando o vencimento segue pela saída "Prazo expirado", escrita ou padrão', async () => {
    renderTimed(timedDocument({ label: 'Preencher', dueIn: DUE }));

    expect(
      await screen.findByRole('button', { name: 'Prazo vencido' }),
    ).toBeTruthy();
  });

  it.each(['open-incident', 'reassign'] as const)(
    'não oferece o prazo vencido com a política %s, que a simulação não faz',
    async (onExpiry) => {
      renderTimed(timedDocument({ label: 'Preencher', dueIn: DUE, onExpiry }));

      await screen.findByRole('button', { name: 'Concluir' });

      expect(
        screen.queryByRole('button', { name: 'Prazo vencido' }),
      ).toBeNull();
    },
  );
});

describe('SimulationRun: sinais escutados', () => {
  const subscription = (
    type: 'subscription-opened' | 'subscription-closed',
    signalName: string,
  ) => ({ type, step: 'review', token: 't-review', signalName });

  it('oferece o sinal que a etapa abriu e ainda não fechou', () => {
    render(
      <SimulationRun
        documentText={serializeDocument(document)}
        result={{
          ...REVIEW_OPENED,
          trail: [
            ...REVIEW_OPENED.trail,
            subscription('subscription-opened', 'velho'),
            subscription('subscription-opened', 'pago'),
            subscription('subscription-closed', 'velho'),
          ],
        }}
        busy={false}
        onAct={vi.fn()}
      />,
    );

    expect(
      (screen.getByLabelText('Nome do sinal') as HTMLInputElement).value,
    ).toBe('pago');
  });
});

describe('SimulationRun: subprocesso aberto por dentro', () => {
  const scope = openStep({
    token: 't-scope',
    step: 'review',
    kind: 'subprocess',
    name: 'Análise',
    state: 'scope',
    waiting: null,
    resolution: null,
  });

  function renderScope(overrides: Partial<SimulationResult>) {
    render(
      <SimulationRun
        documentText={serializeDocument(document)}
        result={{ ...REVIEW_OPENED, open: [scope], ...overrides }}
        busy={false}
        onAct={vi.fn()}
      />,
    );
    return screen.queryByRole('region', { name: 'Análise' });
  }

  it('fica fora da lista sem evento de borda que possa disparar', () => {
    expect(renderScope({})).toBeNull();
  });

  it('entra na lista enquanto a borda dele espera a mensagem do cliente', () => {
    const region = renderScope({
      trail: [
        ...REVIEW_OPENED.trail,
        {
          type: 'message-wait-opened',
          step: 'review',
          token: 't-scope',
          exception: 'b1',
          messageName: 'pedido.cancelado',
        },
      ],
    });

    const name = within(region as HTMLElement).getByLabelText(
      'Nome da mensagem',
    ) as HTMLInputElement;
    expect(name.value).toBe('pedido.cancelado');
  });
});

describe('SimulationRun: mensagens esperadas', () => {
  const wait = (
    type: 'message-wait-opened' | 'message-wait-closed',
    messageName: string,
    exception: string | null = null,
  ) => ({ type, step: 'review', token: 't-review', exception, messageName });

  it('oferece a mensagem que a etapa ainda espera e fecha só a espera igual', () => {
    render(
      <SimulationRun
        documentText={serializeDocument(document)}
        result={{
          ...REVIEW_OPENED,
          trail: [
            ...REVIEW_OPENED.trail,
            wait('message-wait-opened', 'velha'),
            wait('message-wait-opened', 'pedido'),
            wait('message-wait-opened', 'pedido', 'borda'),
            wait('message-wait-closed', 'velha'),
            wait('message-wait-closed', 'pedido'),
          ],
        }}
        busy={false}
        onAct={vi.fn()}
      />,
    );

    expect(
      (screen.getByLabelText('Nome da mensagem') as HTMLInputElement).value,
    ).toBe('pedido');
  });

  it('entrega a todas as esperas a mensagem que casa pelos dados do processo', () => {
    const name = 'pedido.recebido';
    const onDeliver = vi.fn();
    const other = openStep({ token: 't-ok', step: 'ok', name: 'Conferir' });
    render(
      <SimulationRun
        documentText={serializeDocument(document)}
        declarations={SUBSCRIBED_DECLARATIONS}
        result={{
          ...REVIEW_OPENED,
          open: [...REVIEW_OPENED.open, other],
          trail: [
            ...REVIEW_OPENED.trail,
            wait('message-wait-opened', name),
            { ...wait('message-wait-opened', name), step: 'ok', token: 't-ok' },
          ],
          correlations: [
            { key: 'k-pedido', step: null, values: {}, failed: [] },
          ],
        }}
        busy={false}
        onAct={vi.fn()}
        onDeliver={onDeliver}
      />,
    );
    const review = within(screen.getByRole('region', { name: 'Revisar' }));

    expect(
      review.getByText(/chega a todas estas esperas: Revisar; Conferir\./),
    ).toBeTruthy();
    fireEvent.click(review.getByRole('button', { name: 'Informar mensagem' }));

    const [answers] = onDeliver.mock.calls[0];
    expect(answers).toMatchObject([
      { step: 'review', token: 't-review', message: name },
      { step: 'ok', token: 't-ok', message: name },
    ]);
  });
});

describe('SimulationRun: chaves de correlação', () => {
  function renderKeys(
    result: SimulationResult,
    declarations: Declarations = CORRELATION_DECLARATIONS,
  ) {
    render(
      <SimulationRun
        documentText={serializeDocument(document)}
        declarations={declarations}
        result={result}
        busy={false}
        onAct={vi.fn()}
      />,
    );
    return screen.getByRole('region', { name: 'Chaves de correlação' });
  }

  const correlation = {
    key: 'k-pedido',
    step: null,
    values: { 'p-valor': 1500 },
    failed: [],
  };

  it('mostra a chave que nenhuma mensagem preencheu ainda', () => {
    const keys = renderKeys(REVIEW_OPENED);

    expect(within(keys).getByText('Pedido')).toBeTruthy();
    expect(within(keys).getByText(/Ainda sem valor/)).toBeTruthy();
  });

  it('mostra o valor da chave e a linha da mensagem que a preencheu', () => {
    const keys = renderKeys({
      ...REVIEW_OPENED,
      trail: [
        ...REVIEW_OPENED.trail,
        {
          type: 'correlation-updated',
          step: 'review',
          name: 'Revisar',
          messageName: 'pedido.recebido',
          key: 'k-pedido',
          keyName: 'Pedido',
          origin: 'received',
        },
      ],
      correlations: [correlation],
    });

    expect(within(keys).getByText('Valor do pedido')).toBeTruthy();
    expect(within(keys).getByText('1500')).toBeTruthy();
    expect(
      screen.getByText(
        'Revisar: a mensagem pedido.recebido recebida preencheu a chave de correlação Pedido.',
      ),
    ).toBeTruthy();
  });

  it('diz que os dados mudaram a chave, e de onde sai a que ainda não tem valor', () => {
    const keys = renderKeys(
      {
        ...REVIEW_OPENED,
        trail: [
          ...REVIEW_OPENED.trail,
          {
            type: 'correlation-updated',
            key: 'k-pedido',
            keyName: 'Pedido',
            origin: 'context',
          },
        ],
        correlations: [
          { ...correlation, values: {}, failed: ['Valor do pedido'] },
        ],
      },
      SUBSCRIBED_DECLARATIONS,
    );

    expect(
      screen.getByText(
        'Os dados do processo mudaram a chave de correlação Pedido (Valor do pedido).',
      ),
    ).toBeTruthy();
    expect(within(keys).getByText(/^Calculada pelos dados/)).toBeTruthy();
    expect(
      within(keys).getByText(
        /não tem um dado que sirva para Valor do pedido \(etapas\.pedido\.valor\)/,
      ),
    ).toBeTruthy();
  });

  it('diz a chave que ficou sem valor', () => {
    const keys = renderKeys({
      ...REVIEW_OPENED,
      correlations: [
        { ...correlation, values: {}, failed: ['Valor do pedido'] },
      ],
    });

    expect(
      within(keys).getByText(
        'Sem valor: não foi possível calcular Valor do pedido. Na execução, só a mensagem endereçada à etapa chega.',
      ),
    ).toBeTruthy();
  });

  it('diz a etapa que chamou o processo dono da chave', () => {
    const keys = renderKeys({
      ...REVIEW_OPENED,
      correlations: [
        { ...correlation, step: 'review' },
        { ...correlation, step: 'sumiu' },
      ],
    });

    expect(
      within(keys).getByText(', do processo chamado em Revisar'),
    ).toBeTruthy();
    expect(
      within(keys).getByText(', do processo chamado em Etapa sem nome'),
    ).toBeTruthy();
  });

  it('sem chave declarada nem preenchida, não há seção', () => {
    renderRun(REVIEW_OPENED);

    expect(
      screen.queryByRole('region', { name: 'Chaves de correlação' }),
    ).toBeNull();
  });
});
