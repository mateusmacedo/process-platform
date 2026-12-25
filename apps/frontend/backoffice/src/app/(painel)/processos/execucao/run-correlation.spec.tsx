import { screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';

import { payloadOfText } from '../document-payload';
import type { Declarations } from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const SECTION = { name: 'Chaves de correlação' };
const VALUE = 987654321;

function drawing(declarations: Declarations | undefined) {
  return payloadOfText(
    serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [block({ id: 'start', type: 'start', data: { label: '' } })],
        edges: [],
      },
      declarations,
    }),
  );
}

interface OpenParams {
  readonly run: Partial<RunData>;
  readonly declarations?: Declarations;
}

async function openRun({ run, declarations }: OpenParams) {
  const runs = fakeRunApi([fakeRun(run)]);
  runs.setTimeline('run-1', [
    fakeTimelineEntry({
      type: 'run.message-rejected.v1',
      body: {
        messageName: 'pedido.recebido',
        reason: 'correlation_mismatch',
        values: { valor: VALUE },
      },
    }),
  ]);
  renderRunScreen({
    runs,
    permissions: ['executions:read'],
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: drawing(declarations) ?? {} }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
  await screen.findByRole('heading', { name: 'Compras' });
}

describe('RunDiagram: chaves de correlação da execução', () => {
  it('mostra o valor de cada propriedade, com os nomes das definições da versão', async () => {
    await openRun({
      declarations: CORRELATION_DECLARATIONS,
      run: {
        correlationKeys: [
          { key: 'k-pedido', values: { 'p-valor': VALUE }, missing: [] },
        ],
      },
    });
    const key = within(screen.getByRole('region', SECTION)).getByRole(
      'listitem',
      { name: 'Chave Pedido' },
    );

    expect(within(key).getByText('Valor do pedido')).toBeTruthy();
    expect(within(key).getByText(String(VALUE))).toBeTruthy();
  });

  it('diz que a chave sem valor só deixa chegar a mensagem endereçada', async () => {
    await openRun({
      declarations: CORRELATION_DECLARATIONS,
      run: {
        correlationKeys: [
          { key: 'k-pedido', values: {}, missing: ['Valor do pedido'] },
        ],
      },
    });

    expect(
      within(screen.getByRole('region', SECTION)).getByText(
        'Sem valor: não foi possível calcular Valor do pedido. A execução só recebe a mensagem endereçada a ela: registre-a na etapa que a espera.',
      ),
    ).toBeTruthy();
  });

  it('diz a chave que nenhuma mensagem preencheu ainda', async () => {
    await openRun({ declarations: CORRELATION_DECLARATIONS, run: {} });

    expect(
      within(screen.getByRole('region', SECTION)).getByText(/Ainda sem valor/),
    ).toBeTruthy();
  });

  it('sem chave na versão, não mostra a seção', async () => {
    await openRun({ run: {} });

    expect(screen.queryByRole('region', SECTION)).toBeNull();
  });

  it('não escreve o valor da chave no log do navegador nem no texto da recusa', async () => {
    const methods = ['log', 'info', 'warn', 'error', 'debug'] as const;
    const spies = methods.map((method) =>
      vi.spyOn(console, method).mockImplementation(() => {}),
    );
    await openRun({
      declarations: CORRELATION_DECLARATIONS,
      run: {
        correlationKeys: [
          { key: 'k-pedido', values: { 'p-valor': VALUE }, missing: [] },
        ],
      },
    });

    const written = spies.flatMap((spy) => spy.mock.calls.flat().map(String));
    const rejections = screen.getAllByText(/recusada: ela é de outra execução/);
    vi.restoreAllMocks();

    expect(written.join('\n')).not.toContain(String(VALUE));
    for (const rejection of rejections) {
      expect(rejection.textContent).not.toContain(String(VALUE));
    }
  });
});

describe('RunDiagram: chave calculada pelos dados do processo', () => {
  const calculatedKey = () =>
    within(
      within(screen.getByRole('region', SECTION)).getByRole('listitem', {
        name: 'Chave Pedido',
      }),
    );

  it('mostra desde o início por que a chave ainda não tem valor e de onde ele sai', async () => {
    await openRun({
      declarations: SUBSCRIBED_DECLARATIONS,
      run: {
        correlationKeys: [
          { key: 'k-pedido', values: {}, missing: ['Valor do pedido'] },
        ],
      },
    });

    expect(calculatedKey().getByText(/^Calculada pelos dados/)).toBeTruthy();
    expect(
      calculatedKey().getByText(
        /^Ainda sem valor: o processo não tem um dado que sirva para Valor do pedido \(etapas\.pedido\.valor\)\. A chave se preenche sozinha quando ele existir\./,
      ),
    ).toBeTruthy();
  });

  it('mostra o valor quando o dado existe e continua dizendo que ele muda com os dados', async () => {
    await openRun({
      declarations: SUBSCRIBED_DECLARATIONS,
      run: {
        correlationKeys: [
          { key: 'k-pedido', values: { 'p-valor': VALUE }, missing: [] },
        ],
      },
    });

    expect(calculatedKey().getByText(String(VALUE))).toBeTruthy();
    expect(calculatedKey().getByText(/muda quando eles mudam\.$/)).toBeTruthy();
  });
});
