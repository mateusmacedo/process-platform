import type { SimulationEffect } from '@/shared/api/process-simulation-contract';
import { EMPTY_DECLARATIONS } from './model/declarations';
import { SUBSCRIBED_DECLARATIONS } from './model/declarations-test-kit';
import { trailLines } from './simulation-trail-text';

const COMPLETED = { kind: 'completed', label: 'Concluído' };

function linesOf(trail: readonly SimulationEffect[]) {
  return trailLines({ trail, declarations: EMPTY_DECLARATIONS });
}

function lineOf(effect: SimulationEffect) {
  const [line] = linesOf([effect]);
  return line;
}

describe('trailLines', () => {
  it('diz que o processo começou', () => {
    expect(lineOf({ type: 'process-started' })).toEqual({
      key: '0:process-started',
      text: 'Processo iniciado.',
      details: [],
    });
    expect(
      lineOf({ type: 'process-started', at: { step: 's', name: 'Loja' } }).text,
    ).toBe('Processo iniciado no Início "Loja".');
    expect(
      lineOf({
        type: 'process-started',
        at: { step: 's', name: 'Rotina', event: { kind: 'timer' } },
      }).text,
    ).toBe('Processo iniciado pelo tempo, no Início "Rotina".');
  });

  it('diz o evento que decidiu a corrida e as esperas que saíram', () => {
    expect(
      lineOf({
        type: 'event-race-decided',
        step: 'g',
        name: 'O que chega primeiro?',
        winner: 'r',
        winnerName: 'Resposta',
        lost: [{ step: 'p', name: 'Prazo' }],
      }),
    ).toEqual({
      key: '0:event-race-decided',
      text: 'O que chega primeiro?: seguiu por Resposta, o primeiro evento a ocorrer.',
      details: ['Saiu da espera: Prazo.'],
    });
  });

  it.each([
    ['person', 'espera uma pessoa'],
    ['activity', 'espera o resultado da atividade'],
    ['message', 'espera uma mensagem'],
    ['time', 'espera o prazo'],
  ] as const)('diz o que a etapa aberta espera de %s', (waiting, text) => {
    const line = lineOf({
      type: 'step-opened',
      step: 'a',
      name: 'Pedido',
      token: 't',
      kind: 'task',
      waiting,
    });

    expect(line.text).toBe(`Pedido: etapa aberta, ${text}.`);
  });

  it('diz que o ciclo parou e o que acontece na execução', () => {
    const stopped = {
      type: 'cycle-stopped',
      step: 'back',
      name: 'Voltar',
      maxPasses: 100,
    } as const;

    expect(lineOf(stopped).text).toBe(
      'Voltar: ciclo parado depois de 100 passagens; na execução, abre uma intervenção.',
    );
  });

  it('diz a passagem pelo Laço, a saída seguida e o limite atingido', () => {
    const passed = {
      type: 'loop-passed',
      step: 'again',
      name: 'De novo?',
      pass: 2,
      maxPasses: 3,
      exhausted: false,
    } as const;

    expect(lineOf(passed).text).toBe(
      'De novo?: passagem 2 de 3, segue por Repetir.',
    );
    expect(lineOf({ ...passed, pass: 4, exhausted: true }).text).toBe(
      'De novo?: limite atingido depois de 3 passagens, segue por Limite atingido.',
    );
    expect(
      lineOf({ ...passed, pass: 2, maxPasses: 1, exhausted: true }).text,
    ).toBe(
      'De novo?: limite atingido depois de 1 passagem, segue por Limite atingido.',
    );
  });

  it('mostra quem concluiu a etapa, os valores e a observação', () => {
    const line = lineOf({
      type: 'step-resolved',
      step: 'a',
      name: 'Pedido',
      by: 'person',
      exits: [],
      entries: [{ label: 'Valor', text: '1500' }],
      note: 'urgente',
    });

    expect(line.text).toBe('Pedido: concluída por uma pessoa.');
    expect(line.details).toEqual(['Valor: 1500', 'Observação: urgente']);
  });

  it.each([
    ['activity', 'pelo resultado da atividade'],
    ['deadline', 'pelo prazo vencido'],
    ['message', 'pela mensagem recebida'],
    ['engine', 'pelo próprio processo'],
  ] as const)('diz que a etapa foi concluída %s', (by, text) => {
    const line = lineOf({
      type: 'step-resolved',
      step: 'a',
      name: 'Aviso',
      by,
      exits: [],
      entries: [],
      note: null,
    });

    expect(line).toMatchObject({
      text: `Aviso: concluída ${text}.`,
      details: [],
    });
  });

  it('diz por onde a pessoa escolheu seguir', () => {
    const line = lineOf({
      type: 'step-resolved',
      step: 'a',
      name: 'Aprovação',
      by: 'person',
      exits: [
        { id: 'approved', name: 'Aprovado', condition: null },
        { id: 'urgent', name: 'Urgente', condition: null },
      ],
      entries: [],
      note: null,
    });

    expect(line.text).toBe(
      'Aprovação: concluída por uma pessoa, seguindo por Aprovado, Urgente.',
    );
  });

  it('mostra a condição que escolheu o caminho da decisão', () => {
    const line = lineOf({
      type: 'decision-taken',
      step: 'd',
      name: 'Valor alto?',
      exits: [
        { id: 'sim', name: 'Sim', condition: 'etapas.pedido.valor > 1000' },
      ],
      byDefault: false,
    });

    expect(line.text).toBe('Valor alto?: seguiu por Sim.');
    expect(line.details).toEqual([
      'Condição de Sim: etapas.pedido.valor > 1000',
    ]);
  });

  it('diz que nenhuma condição valeu e a decisão seguiu pelo caminho padrão', () => {
    const line = lineOf({
      type: 'decision-taken',
      step: 'd',
      name: 'Região',
      exits: [{ id: 'outras', name: 'Outras', condition: null }],
      byDefault: true,
    });

    expect(line).toMatchObject({
      text: 'Região: nenhuma condição valeu, seguiu pelo caminho padrão Outras.',
      details: [],
    });
  });

  it('mostra a regra que não decidiu e deixou a escolha com uma pessoa', () => {
    const line = lineOf({
      type: 'decision-left-to-person',
      step: 'd',
      name: 'Região',
      reason: 'Nenhuma condição foi atendida. A escolha ficou com uma pessoa.',
    });

    expect(line.text).toBe(
      'Região: Nenhuma condição foi atendida. A escolha ficou com uma pessoa.',
    );
  });

  it.each([
    [true, true, ' por uma pessoa; interrompe a atividade'],
    [false, true, ' por uma pessoa; a atividade continua'],
    [true, false, '; interrompe a atividade'],
  ])(
    'diz se o evento de borda acionado interrompe a atividade (%s) e se foi uma pessoa (%s)',
    (interrupting, byPerson, ending) => {
      const line = lineOf({
        type: 'exception-raised',
        step: 'pay',
        name: 'Pagamento',
        exception: 'x',
        exceptionName: 'Cartão recusado',
        interrupting,
        byPerson,
        note: 'gateway fora',
      });

      expect(line.text).toBe(
        `Pagamento: evento de borda Cartão recusado acionado${ending}.`,
      );
      expect(line.details).toEqual(['Observação: gateway fora']);
    },
  );

  it('mostra as entradas e as saídas do subprocesso, com o valor de cada tipo', () => {
    const entered = lineOf({
      type: 'subprocess-entered',
      step: 'pay',
      name: 'Pagamento',
      inputs: {
        valor: 1500,
        aprovado: true,
        nota: null,
        texto: 'a',
        lista: [1, 2],
        cliente: { nome: 'Ana', cidade: 'Recife' },
        itens: [{ produto: 'Caixa', quantidade: 2 }, { produto: 'Fita' }],
      },
    });
    const finished = lineOf({
      type: 'subprocess-finished',
      step: 'pay',
      name: 'Pagamento',
      outputs: { situacao: 'Aprovado' },
    });

    expect(entered.text).toBe('Pagamento: entrou no subprocesso.');
    expect(entered.details).toEqual([
      'valor: 1500',
      'aprovado: Sim',
      'nota: vazio',
      'texto: a',
      'lista: 1, 2',
      'cliente: nome: Ana; cidade: Recife',
      'itens: Linha 1: produto: Caixa, quantidade: 2\nLinha 2: produto: Fita',
    ]);
    expect(finished.text).toBe('Pagamento: subprocesso concluído.');
    expect(finished.details).toEqual(['situacao: Aprovado']);
  });

  it('mostra o marco, o caminho encerrado, o fim do processo e o problema da etapa', () => {
    const lines = linesOf([
      {
        type: 'milestone-reached',
        step: 'a',
        name: 'Aprovação',
        milestone: 'Em aprovação',
      },
      { type: 'path-ended', step: 'f', name: 'Fim', outcome: COMPLETED },
      { type: 'process-finished', outcome: COMPLETED },
      {
        type: 'node-problem',
        step: 'p',
        name: 'Pagamento',
        code: 'input-failed',
        message: 'A entrada não pôde ser calculada.',
      },
    ]);

    expect(lines.map((line) => line.text)).toEqual([
      'Aprovação: marco Em aprovação alcançado.',
      'Fim: caminho encerrado, Concluído.',
      'Fim do processo: Concluído.',
      'Pagamento: A entrada não pôde ser calculada.',
    ]);
    expect(lines.map((line) => line.key)).toEqual([
      '0:milestone-reached',
      '1:path-ended',
      '2:process-finished',
      '3:node-problem',
    ]);
  });

  it('mostra a chave que os dados do processo mudaram, com as propriedades dela', () => {
    const [line] = trailLines({
      trail: [
        {
          type: 'correlation-updated',
          key: 'k-pedido',
          keyName: 'Pedido',
          origin: 'context',
        },
      ],
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(line).toEqual({
      key: '0:correlation-updated',
      text: 'Os dados do processo mudaram a chave de correlação Pedido (Valor do pedido).',
      details: [],
    });
  });
});

describe('trailLines: erros', () => {
  const base = { step: 'fim', name: 'Falhou', errorName: 'Recusado' };

  it('diz quem lançou e captura o erro', () => {
    const thrown = lineOf({
      ...base,
      type: 'error-thrown',
      errorCode: 'REC',
      origin: 'event',
    });
    const fromActivity = lineOf({
      ...base,
      type: 'error-thrown',
      errorCode: 'Recusado',
      origin: 'activity',
    });
    const caught = lineOf({
      type: 'error-caught',
      step: 'a',
      name: 'Pagamento',
      exception: 'b',
      exceptionName: 'Recusa',
      errorCode: 'REC',
    });
    const anyCaught = lineOf({
      type: 'error-caught',
      step: 'a',
      name: 'Pagamento',
      exception: 'b',
      exceptionName: 'Recusa',
      errorCode: null,
    });

    expect(thrown.text).toBe('Falhou: erro Recusado (REC) lançado pelo fim.');
    expect(fromActivity.text).toBe(
      'Falhou: erro Recusado lançado pela atividade.',
    );
    expect(caught.text).toBe(
      'Pagamento: erro REC capturado pela borda Recusa.',
    );
    expect(anyCaught.text).toBe('Pagamento: erro capturado pela borda Recusa.');
  });

  it('diz o que acontece sem captura', () => {
    const end = lineOf({
      ...base,
      type: 'error-unresolved',
      token: 't1',
      errorCode: null,
      origin: 'child',
    });
    const activity = lineOf({
      ...base,
      type: 'error-unresolved',
      token: 't1',
      errorCode: null,
      origin: 'activity',
    });
    const propagated = lineOf({
      type: 'error-propagated',
      errorName: 'Recusado',
      errorCode: 'REC',
      values: { motivo: 'x' },
    });

    expect(end.text).toContain('confirme o fim do caminho');
    expect(activity.text).toContain('abre uma intervenção');
    expect(propagated.text).toBe(
      'Erro Recusado (REC) sem captura: sobe para o processo que chamou.',
    );
    expect(propagated.details).toEqual(['motivo: x']);
  });
});

describe('trailLines: término', () => {
  const termination = {
    type: 'scope-terminated',
    scope: null,
    step: 'fim',
    name: 'Pedido recusado',
    cancelledActivities: ['cobrar'],
    cancelledSteps: 2,
    cancelledItems: 0,
    droppedArrivals: 0,
  } as const;

  it('diz que o Fim encerrou o processo, o que saiu e o efeito possível', () => {
    expect(lineOf(termination)).toEqual({
      key: '0:scope-terminated',
      text: 'Pedido recusado: término, encerrou tudo no processo.',
      details: [
        '2 etapas abertas foram encerradas.',
        '1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.',
      ],
    });
  });

  it('num subprocesso, diz qual pelo nome que a trilha já deu', () => {
    const lines = linesOf([
      {
        type: 'subprocess-entered',
        step: 'conferencia',
        name: 'Conferência',
        inputs: {},
      },
      { ...termination, scope: 'conferencia', step: 'conferencia/fim' },
    ]);

    expect(lines[1].text).toBe(
      'Pedido recusado: término, encerrou tudo no subprocesso Conferência.',
    );
  });

  it('sem o nome na trilha, usa o endereço do subprocesso', () => {
    expect(lineOf({ ...termination, scope: 'conferencia' }).text).toContain(
      'no subprocesso conferencia',
    );
  });
});
