import { fakeTimelineEntry } from '@/shared/api/run-api-fake';
import type { UnknownRecord } from '@/shared/process/stored-values';

import { runStartedText, takenStart } from './run-start-text';
import { timelineText } from './timeline-text';

const BY_MESSAGE = {
  step: 'pedido',
  stepName: 'Pedido chegou',
  trigger: 'message',
  eventName: 'pedido',
};

const started = (body: UnknownRecord) =>
  fakeTimelineEntry({ type: 'run.started.v1', body });
const taken = (body: UnknownRecord) =>
  fakeTimelineEntry({ type: 'run.start-taken.v1', body });
const received = (body: UnknownRecord) =>
  fakeTimelineEntry({ type: 'run.inputs-received.v1', body });

describe('como a execução começou', () => {
  it.each([
    ['manual', 'à mão no cartão'],
    ['column', 'pela coluna do vínculo'],
    ['automation', 'por uma automação do quadro'],
    ['event', 'por um evento'],
  ] as const)('diz quem a começou por %s', (trigger, text) => {
    expect(runStartedText({ trigger })).toBe(text);
    expect(timelineText(started({ trigger }))).toBe(
      `Processo iniciado ${text}`,
    );
  });

  it('diz o evento e o Início dele', () => {
    const start = {
      step: 'pedido',
      name: 'Pedido chegou',
      kind: 'message',
      eventName: 'pedido',
    } as const;

    expect(runStartedText({ trigger: 'event', start })).toBe(
      'pela mensagem pedido, no Início "Pedido chegou"',
    );
  });

  it('diz o Início sem gatilho que o vínculo escolheu', () => {
    const start = { step: 'loja', name: 'Loja' };

    expect(runStartedText({ trigger: 'column', start })).toBe(
      'pela coluna do vínculo, no Início "Loja"',
    );
  });

  it('o gatilho desconhecido fica como o da coluna', () => {
    expect(timelineText(started({ trigger: 'toString' }))).toBe(
      'Processo iniciado pela coluna do vínculo',
    );
  });
});

describe('Início usado na linha do tempo', () => {
  it('diz o evento e o Início, e nunca a carga', () => {
    const text = timelineText(taken({ ...BY_MESSAGE, values: { cpf: '123' } }));

    expect(text).toBe(
      'Começou pela mensagem pedido, no Início "Pedido chegou"',
    );
  });

  it.each([
    [
      { step: 'mes', stepName: 'Todo mês', trigger: 'timer' },
      'Começou pelo tempo, no Início "Todo mês"',
    ],
    [{ step: 'loja', stepName: 'Loja' }, 'Começou no Início "Loja"'],
    [{}, 'Início do processo escolhido'],
  ])('diz por onde começou em %j', (body, text) => {
    expect(timelineText(taken(body))).toBe(text);
  });

  it('só o fato do Início usado traz o Início', () => {
    expect(takenStart(taken(BY_MESSAGE))).toMatchObject({
      step: 'pedido',
      kind: 'message',
    });
    expect(takenStart(started(BY_MESSAGE))).toBeUndefined();
  });
});

describe('dados da chamada na linha do tempo', () => {
  it('diz os nomes dos dados que a execução recebeu', () => {
    expect(timelineText(received({ inputs: ['cpf', 'pedido', 7] }))).toBe(
      'Dados da chamada recebidos: cpf, pedido',
    );
  });

  it.each([{}, { inputs: [] }])(
    'sem nomes em %j, diz só que chegaram',
    (body) => {
      expect(timelineText(received(body))).toBe('Dados da chamada recebidos');
    },
  );
});
