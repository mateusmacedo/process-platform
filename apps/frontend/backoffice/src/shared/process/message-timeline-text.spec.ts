import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { formatMoment } from './process-moment';
import { timelineText } from './timeline-text';

const textOf = (type: string, body: Readonly<Record<string, unknown>> = {}) =>
  timelineText(fakeTimelineEntry({ type, body }));

const DUE_AT = '2026-12-12T09:00:00.000Z';

const BODY = {
  activationId: 'token-1',
  messageId: 'msg-1',
  step: 'a',
  stepName: 'Cobrar',
  messageName: 'pedido.recebido',
  exceptionName: 'Cancelado',
  activityTitle: 'Chamada HTTP',
};

describe('linha do tempo: mensagens', () => {
  it.each<[string, Readonly<Record<string, unknown>>, string]>([
    [
      'run.message-wait-started.v1',
      { messageNames: ['pedido.recebido'] },
      'Etapa "Cobrar" esperando a mensagem "pedido.recebido"',
    ],
    [
      'run.message-wait-started.v1',
      { messageNames: ['a', 'b', 'c'] },
      'Etapa "Cobrar" esperando uma das mensagens "a", "b" e "c"',
    ],
    [
      'run.message-wait-withdrawn.v1',
      { reason: 'interrupted' },
      'Espera da mensagem retirada: a etapa foi interrompida por uma exceção ou pelo prazo',
    ],
    [
      'run.message-wait-withdrawn.v1',
      { reason: 'path_ended' },
      'Espera da mensagem retirada: o caminho da etapa terminou',
    ],
    [
      'run.message-sent.v1',
      { values: {} },
      'Mensagem "pedido.recebido" enviada na etapa "Cobrar"',
    ],
    [
      'run.message-caught.v1',
      { interrupting: true },
      'Mensagem "pedido.recebido" capturada pela borda "Cancelado" na etapa "Cobrar"',
    ],
    [
      'run.message-caught.v1',
      { interrupting: false },
      'Mensagem "pedido.recebido" capturada pela borda "Cancelado" na etapa "Cobrar", sem interromper a atividade',
    ],
    [
      'run.message-requested.v1',
      { values: {} },
      'Mensagem "pedido.recebido" registrada',
    ],
    [
      'run.message-rejected.v1',
      { reason: 'run_closed' },
      'Mensagem "pedido.recebido" recusada: a execução já estava encerrada',
    ],
    [
      'run.message-rejected.v1',
      { reason: 'activation_not_waiting' },
      'Mensagem "pedido.recebido" recusada: a etapa não esperava mais esta mensagem',
    ],
    [
      'run.message-rejected.v1',
      { reason: 'correlation_mismatch' },
      'Mensagem "pedido.recebido" recusada: ela é de outra execução, porque leva outro valor numa chave de correlação',
    ],
    [
      'run.message-rejected.v1',
      { reason: 'key_not_extracted' },
      'Mensagem "pedido.recebido" recusada: ela não traz um valor que sirva numa chave de correlação que deveria levar',
    ],
    [
      'run.message-sent.v1',
      { values: { numero: 7 }, retention: 'PT24H' },
      'Mensagem "pedido.recebido" enviada na etapa "Cobrar"; se ninguém a esperar, fica guardada por 24 horas',
    ],
    [
      'run.message-sent.v1',
      { retention: 'depois' },
      'Mensagem "pedido.recebido" enviada na etapa "Cobrar"',
    ],
    [
      'run.activity-cancelled.v1',
      {},
      'Atividade "Chamada HTTP" da etapa "Cobrar" cancelada pela mensagem "pedido.recebido": o efeito dela pode ter ocorrido',
    ],
  ])('diz o fato %s com %o', (type, extra, text) => {
    expect(textOf(type, { ...BODY, ...extra })).toBe(text);
  });

  it('diz até quando a etapa espera a mensagem', () => {
    const body = { ...BODY, messageNames: ['aviso'], dueAt: DUE_AT };

    expect(textOf('run.message-wait-started.v1', body)).toBe(
      `Etapa "Cobrar" esperando a mensagem "aviso", prazo até ${formatMoment(DUE_AT)}`,
    );
  });

  it.each([
    ['run.message-wait-started.v1', 'Etapa "sem nome" esperando uma mensagem'],
    ['run.message-wait-withdrawn.v1', 'Espera da mensagem retirada'],
    ['run.message-sent.v1', 'Mensagem enviada na etapa "sem nome"'],
    [
      'run.message-caught.v1',
      'Mensagem capturada pela borda "sem nome" na etapa "sem nome"',
    ],
    ['run.message-requested.v1', 'Mensagem registrada'],
    ['run.message-rejected.v1', 'Mensagem recusada'],
    [
      'run.activity-cancelled.v1',
      'Atividade da etapa "sem nome" cancelada por uma mensagem: o efeito dela pode ter ocorrido',
    ],
  ])('diz o fato %s sem os dados que o serviço não mandou', (type, text) => {
    expect(textOf(type)).toBe(text);
  });
});
