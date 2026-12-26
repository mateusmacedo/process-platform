import { fireEvent, screen, within } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { BlockData, Graph } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import type { StepRepetition } from '../model/repetition';
import { block, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const STEP = 'board';
const TOGGLE = 'Repetir esta etapa';
const SOURCE = 'Quantas instâncias';
const MODE = 'Como as instâncias abrem';
const CEILING = 'Quantas ao mesmo tempo';
const CONDITION = 'Condição de conclusão';
const FIRST_ANSWER = 'repeticao.concluidas >= 1.0';

const ONE_DAY = { amount: 1, unit: 'days' } as const;

const suppliers: StepField = {
  id: 'f-fornecedores',
  label: 'Fornecedores',
  type: 'list',
  itemType: 'text',
  required: true,
};

const BY_LIST: StepRepetition = { mode: 'parallel', source: { kind: 'list' } };

interface StepParams {
  readonly type?: string;
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
}

/** Pedido (com a lista de fornecedores) > Diretoria, a etapa em teste. */
function renderStep({ type = 'approval', data, issues }: StepParams) {
  const graph: Graph = {
    nodes: [
      block({
        id: 'order',
        type: 'human-task',
        data: { label: 'Pedido', fields: [suppliers] },
      }),
      block({ id: STEP, type, data: { label: 'Diretoria', ...data } }),
    ],
    edges: [link({ source: 'order', target: STEP })],
  };
  return renderBlock({ graph, nodeId: STEP, issues });
}

interface IssueParams {
  readonly code: string;
  readonly message: string;
}

function issueOf({ code, message }: IssueParams): ProcessIssue {
  const key = `${code}:${STEP}`;
  return { key, message, severity: 'error', nodeId: STEP };
}

/** A mensagem que aparece junto do controle, e não na lista de problemas do bloco. */
function besideOf(name: string): string {
  const control = screen.getByLabelText(name);
  return control.parentElement?.textContent ?? '';
}

describe('RepetitionFields', () => {
  it('liga a repetição num passo próprio e avisa das saídas da aprovação que somem', () => {
    const commands = renderStep({ data: { dueIn: ONE_DAY } });

    expect(
      screen.getByText(
        /as saídas "Aprovado", "Rejeitado" e "Prazo expirado" deixam de existir, e as conexões que saem delas são removidas/,
      ),
    ).toBeTruthy();
    fireEvent.click(screen.getByLabelText(TOGGLE));

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: { repetition: BY_LIST },
      typing: null,
    });
  });

  it('na tarefa de pessoa, só fala de saída que some quando há prazo', () => {
    renderStep({ type: 'human-task' });

    expect(
      screen.getByText('A etapa passa a abrir uma tarefa por instância.'),
    ).toBeTruthy();
  });

  it('na tarefa de pessoa com prazo, avisa da única saída que some', () => {
    renderStep({ type: 'human-task', data: { dueIn: ONE_DAY } });

    expect(
      screen.getByText(/a saída "Prazo expirado" deixa de existir/),
    ).toBeTruthy();
  });

  it('desliga a repetição e diz, enquanto ligada, como ficam os dados da etapa', () => {
    const commands = renderStep({ data: { repetition: BY_LIST } });

    expect(
      screen.getByText(/uma lista com uma posição por instância, vazia/),
    ).toBeTruthy();
    fireEvent.click(screen.getByLabelText(TOGGLE));

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: { repetition: undefined },
      typing: null,
    });
  });

  it('não aparece no bloco que não abre tarefa para uma pessoa', () => {
    renderStep({ type: 'task' });

    expect(screen.queryByLabelText(TOGGLE)).toBeNull();
  });

  it('usa a lista de uma etapa anterior e fixa as chaves que a expressão cita', () => {
    const commands = renderStep({ data: { repetition: BY_LIST } });

    fireEvent.change(screen.getByLabelText('Lista de uma etapa anterior'), {
      target: { value: 'etapas.pedido.fornecedores' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: {
        repetition: {
          mode: 'parallel',
          source: { kind: 'list', expression: 'etapas.pedido.fornecedores' },
        },
      },
      typing: null,
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'order',
      patch: { key: 'pedido' },
    });
    expect(commands.updateStepField).toHaveBeenCalledWith({
      nodeId: 'order',
      fieldId: 'f-fornecedores',
      patch: { key: 'fornecedores' },
    });
  });

  it('troca a origem para número e escreve quantas instâncias, juntando a digitação', () => {
    const byCount: StepRepetition = {
      mode: 'parallel',
      source: { kind: 'count' },
    };
    const commands = renderStep({ data: { repetition: byCount } });

    fireEvent.change(screen.getByLabelText('Número de instâncias'), {
      target: { value: '3' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: {
        repetition: { ...byCount, source: { kind: 'count', expression: '3' } },
      },
      typing: 'repetition-source',
    });
  });

  it('avisa, na repetição por número com um grupo como candidato, que a mesma pessoa pode assumir mais de uma', () => {
    renderStep({
      data: {
        candidates: [{ kind: 'group', id: 'g-1' }],
        repetition: { mode: 'parallel', source: { kind: 'count' } },
      },
    });

    expect(
      screen.getByText(/a mesma pessoa pode assumir mais de uma instância/),
    ).toBeTruthy();
  });

  it('explica no campo que o candidato por regra não serve para uma por candidato', () => {
    renderStep({
      data: {
        candidates: [{ kind: 'person', expression: 'etapas.pedido.gestor' }],
        repetition: { mode: 'parallel', source: { kind: 'candidates' } },
      },
    });

    expect(screen.getByLabelText(SOURCE).className).toContain('is-invalid');
    expect(besideOf(SOURCE)).toContain(
      'Para um candidato por regra, repita por item de uma lista.',
    );
    expect(screen.queryByLabelText('Lista dos itens')).toBeNull();
  });

  it('abre uma de cada vez sem o teto, e ao mesmo tempo com um teto de 1 a 100', () => {
    const commands = renderStep({
      data: { repetition: { ...BY_LIST, maxConcurrency: 500 } },
    });

    expect(besideOf(CEILING)).toContain('um número inteiro de 1 a 100');
    fireEvent.change(screen.getByLabelText(MODE), {
      target: { value: 'sequential' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: { repetition: { mode: 'sequential', source: { kind: 'list' } } },
      typing: null,
    });
  });

  it('esconde o teto na etapa que abre uma de cada vez', () => {
    renderStep({ data: { repetition: { ...BY_LIST, mode: 'sequential' } } });

    expect(screen.queryByLabelText(CEILING)).toBeNull();
  });

  it('usa a condição pronta de dois aprovarem e grava a chave da própria etapa', () => {
    const commands = renderStep({ data: { repetition: BY_LIST } });

    fireEvent.click(
      screen.getByRole('button', { name: 'Usar a condição "dois aprovam"' }),
    );

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: {
        repetition: {
          ...BY_LIST,
          completionCondition:
            'size(etapas.diretoria.saida.filter(s, s == "Aprovado")) >= 2',
        },
        key: 'diretoria',
      },
      typing: null,
    });
  });

  it('escreve a condição sem mexer na chave quando ela não é citada', () => {
    const commands = renderStep({
      type: 'human-task',
      data: { repetition: BY_LIST },
    });

    expect(screen.queryByText(/dois aprovam/)).toBeNull();
    fireEvent.change(screen.getByLabelText(CONDITION), {
      target: { value: FIRST_ANSWER },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: STEP,
      patch: { repetition: { ...BY_LIST, completionCondition: FIRST_ANSWER } },
      typing: 'repetition-condition',
    });
  });

  it('lista o que as expressões da etapa podem ler, com as respostas dela só para a condição', () => {
    renderStep({ data: { repetition: BY_LIST } });
    const data = screen.getByText('Dados de cada instância')
      .parentElement as HTMLElement;

    expect(within(data).getByText('repeticao.item')).toBeTruthy();
    expect(within(data).getByText('repeticao.terminadas')).toBeTruthy();
    expect(within(data).getByText('etapas.diretoria.saida')).toBeTruthy();
    expect(within(data).getByText('etapas.diretoria.parecer')).toBeTruthy();
  });

  it.each([
    ['empty-repetition-source', 'list', 'Lista dos itens'],
    ['repetition-source-expression', 'count', 'Número de instâncias'],
    ['repetition-condition-expression', 'list', CONDITION],
    ['repetition-without-candidates', 'candidates', SOURCE],
    ['repetition-with-computed-candidates', 'candidates', SOURCE],
    ['invalid-repetition-concurrency', 'list', CEILING],
  ] as const)(
    'mostra o problema %s, da origem %s, no campo "%s"',
    (code, source, name) => {
      const message = `Diretoria: problema ${code}.`;
      renderStep({
        data: { repetition: { mode: 'parallel', source: { kind: source } } },
        issues: [issueOf({ code, message })],
      });

      expect(screen.getByLabelText(name).className).toContain('is-invalid');
      expect(besideOf(name)).toContain(message);
    },
  );

  it.each(['invalid-repetition', 'repetition-exits-connected'])(
    'mostra o problema %s junto da caixa',
    (code) => {
      const message = `Diretoria: problema ${code}.`;
      renderStep({
        data: { repetition: BY_LIST },
        issues: [issueOf({ code, message })],
      });

      expect(
        screen.getAllByRole('alert').map((alert) => alert.textContent),
      ).toContain(message);
    },
  );
});
