import { fireEvent, screen, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';

import type { CallableSource } from '../callable-processes';
import type { Collaboration, MessageFlow } from '../model/collaboration';
import {
  SHOP_COLLABORATION,
  SHOP_GRAPH,
} from '../model/collaboration-test-kit';
import { serializeDocument } from '../model/draft';
import type { ProcessIssue } from '../model/issues';
import {
  card,
  processesWithSides,
  renderTab,
  settleReadings,
} from './collaboration-tab-test-kit';

const ORDER = 'Fluxo de mensagem: Pedido';
const INVERT = {
  name: 'Inverter origem e destino do fluxo Pedido',
};
const [ORDER_FLOW] = SHOP_COLLABORATION.messageFlows;

function choose(field: HTMLElement, value: string) {
  fireEvent.change(field, { target: { value } });
}

function endOf(flow: string, legend: 'Origem' | 'Destino') {
  return within(within(card(flow)).getByRole('group', { name: legend }));
}

const optionsOf = (select: HTMLElement) =>
  within(select)
    .getAllByRole('option')
    .map((option) => option.textContent);

const withFlow = (change: Partial<MessageFlow>): Collaboration => ({
  ...SHOP_COLLABORATION,
  messageFlows: [{ ...ORDER_FLOW, ...change }],
});

describe('CollaborationTab: fluxos de mensagem', () => {
  it('pede um segundo participante para declarar o primeiro fluxo', async () => {
    renderTab({
      initial: {
        ...SHOP_COLLABORATION,
        participants: SHOP_COLLABORATION.participants.slice(0, 1),
        messageFlows: [],
      },
    });
    await settleReadings();

    expect(
      screen.getByText('Nenhum fluxo de mensagem declarado.'),
    ).toBeTruthy();
    expect(screen.getByText(/crie outro participante/)).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Novo fluxo de mensagem' }),
    ).toBeNull();
  });

  it('cria o fluxo, muda o nome e a documentação, escolhe o elemento e remove', async () => {
    const { collaboration } = renderTab({
      initial: { ...SHOP_COLLABORATION, messageFlows: [] },
    });
    await settleReadings();

    fireEvent.click(
      screen.getByRole('button', { name: 'Novo fluxo de mensagem' }),
    );
    const created = card('Fluxo de mensagem: Fluxo 1');
    choose(within(created).getByLabelText('Nome'), 'Pedido');
    choose(within(created).getByLabelText('Documentação'), 'O que comprar');
    choose(endOf(ORDER, 'Origem').getByLabelText('Elemento'), 'fim');

    expect(collaboration()?.messageFlows).toEqual([
      {
        id: 'novo-1',
        name: 'Pedido',
        documentation: [{ text: 'O que comprar' }],
        sourceRef: { participantRef: 'p-loja', elementRef: 'fim' },
        targetRef: { participantRef: 'p-fornecedor' },
      },
    ]);
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover o fluxo de mensagem Pedido',
      }),
    );
    expect(collaboration()?.messageFlows).toEqual([]);
  });

  it('oferece em cada ponta só o que a tabela do BPMN aceita e diz por que o resto não entra', async () => {
    renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();
    const source = endOf(ORDER, 'Origem');

    expect(optionsOf(source.getByLabelText('Elemento'))).toEqual([
      'Na borda do participante',
      'Enviar pedido (Etapa)',
      'Receber (Subprocesso)',
      'Receber › Conferir (Etapa)',
      'Comprado (Fim)',
    ]);
    expect(source.getByText('2 blocos não podem ser origem')).toBeTruthy();
    expect(
      source.getByText(
        'Pedido chegou (Início): só pode ser o destino de um fluxo de mensagem.',
      ),
    ).toBeTruthy();
    expect(
      source.getByText(
        'Tem estoque? (Decisão exclusiva): só participante, atividade e evento de mensagem se ligam a fluxo de mensagem.',
      ),
    ).toBeTruthy();
  });

  it('não oferece o participante da outra ponta e explica o motivo ao leitor de tela', async () => {
    renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    const participant = endOf(ORDER, 'Origem').getByLabelText('Participante');

    expect(optionsOf(participant)).toEqual(['Loja']);
    const helpId = participant.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(helpId)?.textContent).toBe(
      'Fornecedor está na outra ponta: um fluxo só liga participantes diferentes.',
    );
  });

  it('trocar o participante leva a ponta para a borda dele', async () => {
    const { collaboration } = renderTab({
      initial: {
        ...SHOP_COLLABORATION,
        participants: [
          ...SHOP_COLLABORATION.participants,
          { id: 'p-banco', name: 'Banco central' },
        ],
      },
    });
    await settleReadings();

    choose(endOf(ORDER, 'Origem').getByLabelText('Participante'), 'p-banco');

    expect(collaboration()?.messageFlows[0].sourceRef).toEqual({
      participantRef: 'p-banco',
    });
    expect(
      endOf(ORDER, 'Origem').getByText(/não tem processo: o fluxo para/),
    ).toBeTruthy();
  });
});

describe('CollaborationTab: inverter o fluxo', () => {
  it('troca a origem pelo destino quando os dois lados aceitam', async () => {
    const { collaboration } = renderTab({ initial: SHOP_COLLABORATION });
    await settleReadings();

    fireEvent.click(screen.getByRole('button', INVERT));

    expect(collaboration()?.messageFlows[0]).toMatchObject({
      sourceRef: { participantRef: 'p-fornecedor' },
      targetRef: { participantRef: 'p-loja', elementRef: 'enviar' },
    });
  });

  it('recusa com o motivo quando o elemento só vale de um lado, e o aviso some na mudança seguinte', async () => {
    const initial = withFlow({
      sourceRef: { participantRef: 'p-loja', elementRef: 'fim' },
    });
    const { collaboration } = renderTab({ initial });
    await settleReadings();

    fireEvent.click(screen.getByRole('button', INVERT));

    expect(within(card(ORDER)).getByRole('alert').textContent).toBe(
      'Não dá para inverter: Comprado (Fim) só pode ser a origem de um fluxo de mensagem.',
    );
    expect(collaboration()).toEqual(initial);
    choose(endOf(ORDER, 'Origem').getByLabelText('Elemento'), '');
    expect(within(card(ORDER)).queryByRole('alert')).toBeNull();
  });
});

describe('CollaborationTab: elementos de outro processo', () => {
  const documentText = serializeDocument({
    version: 2,
    lanes: [],
    graph: SHOP_GRAPH,
  });
  const initial: Collaboration = {
    ...withFlow({
      targetRef: { participantRef: 'p-fornecedor', elementRef: 'inicio' },
    }),
    participants: [
      SHOP_COLLABORATION.participants[0],
      {
        id: 'p-fornecedor',
        name: 'Fornecedor',
        processRef: { definitionId: 'process-7', name: 'Vender', version: 2 },
      },
    ],
  };

  it('lê a versão publicada uma vez e oferece os elementos dela', async () => {
    const readVersion = vi.fn<CallableSource['readVersion']>(async () => ({
      kind: 'ready',
      documentText,
    }));
    renderTab({ initial, callable: { processes: [], readVersion } });
    const target = endOf(ORDER, 'Destino');
    expect(target.getByText('Lendo os elementos do processo…')).toBeTruthy();
    expect(optionsOf(target.getByLabelText('Elemento'))).toEqual([
      'Na borda do participante',
      'Elemento escolhido',
    ]);

    expect(
      await target.findByRole('option', { name: 'Pedido chegou (Início)' }),
    ).toBeTruthy();
    choose(
      within(card('Participante: Fornecedor')).getByLabelText('Nome'),
      'Quem vende',
    );

    expect(readVersion).toHaveBeenCalledTimes(1);
    expect(readVersion.mock.calls[0][0]).toMatchObject({
      definitionId: 'process-7',
      version: 2,
    });
  });

  it('mostra a falha da leitura da versão e lê de novo a pedido', async () => {
    const readVersion = vi
      .fn<CallableSource['readVersion']>()
      .mockResolvedValueOnce({ kind: 'failed', message: 'Fora do ar.' })
      .mockResolvedValueOnce({ kind: 'ready', documentText: 'x' })
      .mockResolvedValue({ kind: 'ready', documentText });
    renderTab({ initial, callable: { processes: [], readVersion } });
    const target = endOf(ORDER, 'Destino');
    const retry = { name: 'Tentar de novo' };

    expect(await target.findByText(/Fora do ar\./)).toBeTruthy();
    fireEvent.click(target.getByRole('button', retry));
    expect(
      await target.findByText(/Não foi possível ler essa versão do processo/),
    ).toBeTruthy();
    fireEvent.click(target.getByRole('button', retry));

    expect(
      await target.findByRole('option', { name: 'Pedido chegou (Início)' }),
    ).toBeTruthy();
    expect(target.queryByRole('alert')).toBeNull();
  });

  it('mostra a falha do catálogo de nós, que diz de que lado cada bloco fica, e lê de novo', async () => {
    const processes = processesWithSides();
    processes.failNext(
      'listNodeTypes',
      failed({ kind: 'server', status: 500 }),
    );
    renderTab({ initial: SHOP_COLLABORATION, processes });
    const source = endOf(ORDER, 'Origem');

    const alert = await source.findByRole('alert');
    expect(alert.textContent).toContain(
      'Não foi possível ler os elementos do processo. O servidor encontrou um problema.',
    );
    fireEvent.click(source.getByRole('button', { name: 'Tentar de novo' }));

    expect(
      await source.findByRole('option', { name: 'Enviar pedido (Etapa)' }),
    ).toBeTruthy();
  });
});

describe('CollaborationTab: fluxo gravado fora das regras', () => {
  it('mantém à vista o elemento do lado errado, com o problema junto da ponta', async () => {
    const issues: readonly ProcessIssue[] = [
      {
        key: 'message-flow-end-not-allowed:mf-pedido:sourceRef',
        message: 'A origem é o Início, que só pode ser o destino.',
        severity: 'error',
        itemId: 'mf-pedido',
      },
      {
        key: 'message-flow-same-pool:mf-pedido',
        message: 'O fluxo liga dois pontos do mesmo participante.',
        severity: 'error',
        itemId: 'mf-pedido',
      },
    ];
    renderTab({
      initial: withFlow({
        sourceRef: { participantRef: 'p-loja', elementRef: 'inicio' },
        targetRef: { participantRef: 'p-loja' },
      }),
      issues,
    });
    await settleReadings();
    const source = endOf(ORDER, 'Origem');

    expect(optionsOf(source.getByLabelText('Elemento'))).toContain(
      'Pedido chegou (Início), que não vale aqui',
    );
    expect(source.getByLabelText('Elemento').getAttribute('aria-invalid')).toBe(
      'true',
    );
    expect(source.getByText(/A origem é o Início/)).toBeTruthy();
    expect(
      endOf(ORDER, 'Destino')
        .getByLabelText('Elemento')
        .hasAttribute('aria-invalid'),
    ).toBe(false);
    expect(
      screen.getAllByText('O fluxo liga dois pontos do mesmo participante.'),
    ).toHaveLength(1);
  });

  it('diz que o participante ou o elemento não existe mais', async () => {
    renderTab({
      initial: withFlow({
        name: undefined,
        sourceRef: { participantRef: 'p-loja', elementRef: 'sumiu' },
        targetRef: { participantRef: 'p-sumiu', elementRef: 'x' },
      }),
    });
    await settleReadings();
    const flow = 'Fluxo de mensagem: sem nome';

    expect(
      optionsOf(endOf(flow, 'Origem').getByLabelText('Elemento')),
    ).toContain('Elemento que não existe');
    const target = endOf(flow, 'Destino');
    expect(optionsOf(target.getByLabelText('Participante'))).toContain(
      'Participante que não existe',
    );
    expect(
      endOf(flow, 'Origem')
        .getByLabelText('Participante')
        .hasAttribute('aria-describedby'),
    ).toBe(false);
  });
});
