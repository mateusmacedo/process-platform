import { fireEvent, screen, within } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from '../model/declarations-test-kit';
import { DEFAULT_DURATION } from '../model/fields';
import type { ProcessIssue } from '../model/issues';
import { renderBlock } from './block-properties-test-kit';

interface OpenParams {
  readonly kind: BlockKind;
  readonly data?: Partial<BlockData>;
  readonly declarations?: Declarations;
  readonly issues?: readonly ProcessIssue[];
}

/** Abre as propriedades de um bloco só e devolve o que ele pede para gravar. */
function open({ kind, data, declarations, issues }: OpenParams) {
  const commands = renderBlock({
    graph: {
      nodes: [
        {
          id: 'ev',
          type: kind,
          position: { x: 0, y: 0 },
          data: { label: 'Evento', ...data },
        },
      ],
      edges: [],
    },
    nodeId: 'ev',
    declarations,
    issues,
  });
  let count = 0;
  commands.createId.mockImplementation(() => `novo-${++count}`);
  const lastPatch = () => commands.updateBlock.mock.calls.at(-1)?.[0].patch;
  return { commands, lastPatch };
}

const section = (name: string) => screen.getByRole('region', { name });

const click = (name: string) =>
  fireEvent.click(screen.getByRole('button', { name }));

/** O problema do bloco ou, com `itemId`, de uma definição dele. */
function issueOf(code: string, itemId?: string): ProcessIssue {
  return {
    key: itemId === undefined ? `${code}:ev` : `${code}:ev:${itemId}`,
    severity: 'error',
    nodeId: 'ev',
    itemId,
    message: `Problema ${code}`,
  };
}

const TERMINATION = { id: 'd-fim', type: 'terminate' } as const;

const TWO_DAYS = { id: 'd-tempo', type: 'timer', timeDuration: 'P2D' } as const;

const SIGNAL = { id: 'd-sinal', type: 'signal' } as const;

const DEADLINE_LABEL = 'Tem prazo (abre a saída Prazo expirado)';

describe('BlockProperties: Fim', () => {
  it('acrescenta o término, que diz o que encerra e o que não desfaz', () => {
    const { lastPatch } = open({ kind: 'end' });

    expect(section('Resultados do fim').textContent).toContain(
      'Sem resultado: o fim encerra o caminho com o desfecho.',
    );
    click('Encerrar tudo');

    expect(lastPatch()?.eventDefinitions).toEqual([
      { id: 'novo-1', type: 'terminate' },
    ]);
  });

  it('mostra o efeito do término e deixa só removê-lo', () => {
    const { lastPatch } = open({
      kind: 'end',
      data: { eventDefinitions: [TERMINATION] },
    });
    const row = within(screen.getByRole('listitem', { name: 'Término 1' }));

    expect(
      row.getByText(/^Encerra tudo o que ainda está aberto/),
    ).toBeDefined();
    expect(row.getByText(/não é desfeito/)).toBeDefined();
    expect(row.queryByRole('combobox')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Encerrar tudo' })).toBeNull();
    fireEvent.click(row.getByRole('button', { name: 'Remover o término 1' }));

    expect(lastPatch()?.eventDefinitions).toBeUndefined();
  });

  it.each([
    ['error', 'Erro 1', /entrega o erro à borda que o captura/],
    ['escalation', 'Escalação 1', /Avisa a borda que captura a escalação/],
    ['signal', 'Sinal 1', /Avisa todas as execuções que esperam este sinal/],
    ['message', 'Mensagem 1', /Envia a mensagem/],
  ] as const)('diz o que o resultado "%s" faz', (type, name, effect) => {
    open({ kind: 'end', data: { eventDefinitions: [{ id: 'd-1', type }] } });

    expect(
      within(screen.getByRole('listitem', { name })).getByText(effect),
    ).toBeDefined();
    expect(screen.queryByText(/a ordem é/)).toBeNull();
  });

  it('com dois resultados, diz a ordem e dá ao término a entrada vazia de dados', () => {
    const { lastPatch } = open({
      kind: 'end',
      declarations: SAMPLE_DECLARATIONS,
      data: {
        eventDefinitions: [
          { id: 'd-erro', type: 'error', errorRef: 'e-pedido' },
          SIGNAL,
        ],
      },
    });

    expect(screen.getByText(/a ordem é: mensagem, sinal/)).toBeDefined();
    click('Encerrar tudo');

    expect(lastPatch()?.eventInputs?.at(-1)).toEqual({
      definitionId: 'novo-1',
      mappings: [],
    });
  });

  it('não diz o efeito no "Lançar evento", que segue o fluxo', () => {
    open({ kind: 'throw-event', data: { eventDefinitions: [SIGNAL] } });

    expect(screen.queryByText(/encerra este caminho/)).toBeNull();
  });
});

describe('BlockProperties: desfecho do Fim', () => {
  it('diz que vale o do último Fim alcançado', () => {
    const { lastPatch } = open({ kind: 'end' });

    expect(
      screen.getByText(/vale o desfecho do último que chegar/),
    ).toBeDefined();
    fireEvent.change(screen.getByLabelText('Desfecho'), {
      target: { value: 'other' },
    });

    expect(lastPatch()).toEqual({ outcome: 'other', outcomeLabel: '' });
  });

  it('com o término, diz que o dele vale na hora, inclusive pela definição reutilizável', () => {
    open({
      kind: 'end',
      data: { eventDefinitionRefs: ['d-fim'] },
      declarations: { ...EVENT_DECLARATIONS, eventDefinitions: [TERMINATION] },
    });

    expect(screen.getByText(/o desfecho dele vale na hora/)).toBeDefined();
    expect(screen.getByText(/^Encerra tudo o que ainda/)).toBeDefined();
  });

  it('pede o nome do desfecho livre', () => {
    const { lastPatch } = open({
      kind: 'end',
      data: { outcome: 'other', outcomeLabel: '' },
    });

    expect(screen.getByText('Dê um nome ao desfecho.')).toBeDefined();
    fireEvent.change(screen.getByLabelText('Nome do desfecho'), {
      target: { value: 'Devolvido' },
    });

    expect(lastPatch()).toEqual({ outcomeLabel: 'Devolvido' });
  });
});

describe('BlockProperties: Lançar evento', () => {
  it('sem gatilho, é um marco com nome para o quadro', () => {
    const { lastPatch } = open({ kind: 'throw-event' });

    expect(section('Eventos lançados').textContent).toContain(
      'o bloco é um marco',
    );
    fireEvent.change(screen.getByLabelText('Marco do quadro'), {
      target: { value: 'Separação' },
    });

    expect(lastPatch()).toEqual({ milestone: 'Separação' });
  });
});

describe('BlockProperties: Temporizador', () => {
  it('edita o tempo pela definição, sem os campos antigos nem outro gatilho', () => {
    open({ kind: 'timer', data: { eventDefinitions: [TWO_DAYS] } });
    const time = section('Tempo da espera');

    expect(within(time).getByLabelText('Até quando esperar')).toBeDefined();
    expect(within(time).getByLabelText('Duração')).toBeDefined();
    expect(
      within(time).queryByRole('button', { name: /^Adicionar/ }),
    ).toBeNull();
    expect(screen.queryByLabelText('Tipo de espera')).toBeNull();
  });

  it('sem tempo, mostra o problema e o botão de adicionar', () => {
    const { lastPatch } = open({
      kind: 'timer',
      issues: [issueOf('missing-duration')],
    });

    expect(
      within(section('Tempo da espera')).getByText('Problema missing-duration'),
    ).toBeDefined();
    expect(screen.getByText(/^Nenhum tempo escolhido/)).toBeDefined();
    click('Adicionar tempo');

    expect(lastPatch()?.eventDefinitions).toEqual([
      { id: 'novo-1', type: 'timer', timeDuration: 'PT1H' },
    ]);
  });
});

describe('BlockProperties: Aguardar evento', () => {
  it('sem evento, mostra o erro de publicação', () => {
    open({ kind: 'wait-event', issues: [issueOf('missing-event-definition')] });

    expect(
      within(section('Eventos capturados')).getByText(
        'Problema missing-event-definition',
      ),
    ).toBeDefined();
    expect(
      screen.getByText(/escolha o evento que o bloco espera/),
    ).toBeDefined();
  });

  it('na espera antiga, diz que o evento aguardado é registrado por uma pessoa', () => {
    open({ kind: 'wait-event', data: { eventName: 'Pagamento confirmado' } });

    expect(screen.getByText(/que uma pessoa registra/)).toBeDefined();
  });

  it('escolher o tempo apaga o prazo da espera no mesmo passo', () => {
    const { commands, lastPatch } = open({
      kind: 'wait-event',
      data: { deadline: DEFAULT_DURATION },
    });

    click('Adicionar tempo');

    expect(commands.updateBlock).toHaveBeenCalledTimes(1);
    expect(lastPatch()).toHaveProperty('deadline', undefined);
    expect(lastPatch()?.eventDefinitions).toHaveLength(1);
  });

  it('escolher um sinal não mexe no prazo', () => {
    const { lastPatch } = open({
      kind: 'wait-event',
      data: { deadline: DEFAULT_DURATION },
    });

    click('Adicionar sinal');

    expect(lastPatch()).not.toHaveProperty('deadline');
  });

  it('com o tempo, não oferece prazo nem outro gatilho', () => {
    open({ kind: 'wait-event', data: { eventDefinitions: [TWO_DAYS] } });

    expect(screen.queryByLabelText(DEADLINE_LABEL)).toBeNull();
    expect(
      within(section('Eventos capturados')).queryByRole('button', {
        name: /^Adicionar/,
      }),
    ).toBeNull();
  });

  it('com outro gatilho, não oferece o tempo e diz o que fazer', () => {
    open({ kind: 'wait-event', data: { eventDefinitions: [SIGNAL] } });

    expect(
      screen.queryByRole('button', { name: 'Adicionar tempo' }),
    ).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Adicionar mensagem' }),
    ).toBeDefined();
    expect(screen.getByText(/^O tempo fica sozinho no bloco/)).toBeDefined();
  });

  it('o prazo é opcional e entra quando a pessoa marca', () => {
    const { lastPatch } = open({ kind: 'wait-event' });

    fireEvent.click(screen.getByLabelText(DEADLINE_LABEL));

    expect(lastPatch()).toEqual({ deadline: DEFAULT_DURATION });
  });

  it('num desenho com tempo e prazo, mostra o problema e deixa apagar o prazo', () => {
    const { lastPatch } = open({
      kind: 'wait-event',
      data: { eventDefinitions: [TWO_DAYS], deadline: DEFAULT_DURATION },
      issues: [issueOf('conflicting-deadline')],
    });

    expect(
      screen
        .getAllByText('Problema conflicting-deadline')
        .some((item) => item.classList.contains('invalid-feedback')),
    ).toBe(true);
    fireEvent.click(screen.getByLabelText(DEADLINE_LABEL));

    expect(lastPatch()).toHaveProperty('deadline', undefined);
  });
});
