import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { timelineText } from './timeline-text';

describe('timelineText', () => {
  it('diz como o processo começou', () => {
    const manual = fakeTimelineEntry({ body: { trigger: 'manual' } });
    const column = fakeTimelineEntry({ body: { trigger: 'column' } });

    expect(timelineText(manual)).toBe('Processo iniciado à mão no cartão');
    expect(timelineText(column)).toBe(
      'Processo iniciado pela coluna do vínculo',
    );
  });

  it('nomeia a etapa resolvida e diz quando seguiu por mais de um caminho', () => {
    const one = fakeTimelineEntry({
      type: 'run.step-decided.v1',
      body: { stepName: 'Aprovar', exits: ['x'] },
    });
    const many = fakeTimelineEntry({
      type: 'run.step-decided.v1',
      body: { step: 'decidir', exits: ['x', 'y'] },
    });

    expect(timelineText(one)).toBe('Etapa "Aprovar" resolvida');
    expect(timelineText(many)).toBe(
      'Etapa "decidir" resolvida, por mais de um caminho',
    );
  });

  it('diz o resultado do marco, com o motivo da recusa', () => {
    const applied = fakeTimelineEntry({
      type: 'run.milestone-settled.v1',
      body: { milestone: 'Em análise', result: 'applied' },
    });
    const refused = fakeTimelineEntry({
      type: 'run.milestone-settled.v1',
      body: {
        milestone: 'Em análise',
        result: 'refused',
        reason: 'Coluna cheia',
      },
    });

    expect(timelineText(applied)).toBe(
      'Marco "Em análise" aplicado: o cartão mudou de coluna',
    );
    expect(timelineText(refused)).toBe(
      'Marco "Em análise" recusado pelo quadro: Coluna cheia',
    );
  });

  it('diz em palavras o motivo da recusa que o quadro grava pelo código', () => {
    const refused = (reason: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.milestone-settled.v1',
          body: { milestone: 'Em análise', result: 'refused', reason },
        }),
      );

    expect(refused('milestone_superseded')).toBe(
      'Marco "Em análise" recusado pelo quadro: outro marco do mesmo processo tomou o lugar do pedido',
    );
    expect(refused('card_archived')).toBe(
      'Marco "Em análise" recusado pelo quadro: o cartão foi arquivado',
    );
  });

  it('diz como a execução acabou', () => {
    const closed = (body: Record<string, unknown>) =>
      timelineText(fakeTimelineEntry({ type: 'run.closed.v1', body }));

    expect(closed({ cause: 'completed', outcome: { label: 'Aprovado' } })).toBe(
      'Processo concluído: Aprovado',
    );
    expect(closed({ cause: 'completed' })).toBe('Processo concluído');
    expect(closed({ cause: 'cancelled', reason: 'Duplicado' })).toBe(
      'Processo cancelado: Duplicado',
    );
    expect(closed({ cause: 'failed' })).toBe('Falha ao executar');
  });

  it('diz os pedidos, a pausa, a recusa da decisão e a etapa retirada', () => {
    const text = (type: string, body: Record<string, unknown> = {}) =>
      timelineText(fakeTimelineEntry({ type, body }));

    expect(text('run.cancel-requested.v1', { reason: 'Erro' })).toBe(
      'Cancelamento pedido: Erro',
    );
    expect(text('run.pause-requested.v1')).toBe('Pausa pedida');
    expect(text('run.resume-requested.v1')).toBe('Retomada pedida');
    expect(text('run.paused.v1')).toBe('Processo pausado');
    expect(text('run.resumed.v1')).toBe('Processo retomado');
    expect(text('card.milestone-requested.v1', { milestone: 'Fim' })).toBe(
      'Marco "Fim" pedido ao quadro',
    );
    expect(text('run.decision-rejected.v1', { message: 'Valor alto' })).toBe(
      'O processo recusou a decisão: Valor alto',
    );
    expect(text('task.withdrawn.v1', { reason: 'interrupted' })).toBe(
      'Etapa interrompida por um evento de borda ou pelo prazo',
    );
    expect(text('task.withdrawn.v1', { reason: 'path_ended' })).toBe(
      'Etapa fechada: o caminho dela terminou',
    );
    expect(text('task.withdrawn.v1', { reason: 'cancelled' })).toBe(
      'Atividade avulsa cancelada',
    );
    expect(text('task.dispatched.v1', { stepName: 'Revisar' })).toBe(
      'Etapa "Revisar" à espera de uma pessoa',
    );
  });

  it('conta os pedidos de atividade avulsa e a recusa deles', () => {
    const text = (type: string, body: Record<string, unknown> = {}) =>
      timelineText(fakeTimelineEntry({ type, body }));

    expect(text('run.ad-hoc-activity-requested.v1', { name: 'Ligar' })).toBe(
      'Atividade avulsa pedida: Ligar',
    );
    expect(text('run.ad-hoc-activity-requested.v1')).toBe(
      'Atividade avulsa pedida',
    );
    expect(text('run.ad-hoc-activity-cancel-requested.v1')).toBe(
      'Cancelamento da atividade avulsa pedido',
    );
    expect(
      text('run.ad-hoc-activity-rejected.v1', {
        name: 'Ligar',
        reason: 'run_paused',
      }),
    ).toBe('Atividade avulsa "Ligar" recusada: a execução estava pausada');
    expect(
      text('run.ad-hoc-activity-rejected.v1', {
        activationId: 'ad-hoc-1',
        reason: 'activation_not_waiting',
      }),
    ).toBe(
      'Cancelamento da atividade avulsa recusado: a atividade já não estava aberta',
    );
    expect(text('run.ad-hoc-activity-rejected.v1', { reason: 'novo' })).toBe(
      'Cancelamento da atividade avulsa recusado',
    );
  });

  it('diz que a etapa aberta sem candidato espera a indicação de quem a faz', () => {
    const dispatched = (candidates: readonly unknown[]) =>
      timelineText(
        fakeTimelineEntry({
          type: 'task.dispatched.v1',
          body: { stepName: 'Revisar', candidates },
        }),
      );

    expect(dispatched([])).toBe(
      'Etapa "Revisar" sem candidato: indique quem a faz',
    );
    expect(dispatched([{ kind: 'group', id: 'g-1' }])).toBe(
      'Etapa "Revisar" à espera de uma pessoa',
    );
  });

  it('diz a migração: o pedido, o desfazer, a execução nova e a origem da nova', () => {
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.migration-requested.v1',
          body: { requestedBy: 'Maria' },
        }),
      ),
    ).toBe('Migração pedida por Maria');
    expect(
      timelineText(
        fakeTimelineEntry({ type: 'run.migration-aborted.v1', body: {} }),
      ),
    ).toBe('Pedido de migração desfeito');
    expect(
      timelineText(
        fakeTimelineEntry({ type: 'card.run-swap-requested.v1', body: {} }),
      ),
    ).toBe('Troca da reserva do cartão pedida para a execução nova');
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.migrated.v1',
          body: { toVersion: 3, migratedTo: 'run-2' },
        }),
      ),
    ).toBe('Migrada para a versão 3, execução run-2');
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.started.v1',
          body: { trigger: 'manual', migratedFrom: 'run-0' },
        }),
      ),
    ).toBe('Iniciada por migração da execução run-0');
  });

  it('diz que a execução acabou migrada, e não concluída', () => {
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.closed.v1',
          body: { cause: 'migrated' },
        }),
      ),
    ).toBe('Processo migrado para outra execução');
  });

  it('mostra o tipo do fato que a tela não conhece', () => {
    const unknown = fakeTimelineEntry({ type: 'run.algo-novo.v1' });

    expect(timelineText(unknown)).toBe('run.algo-novo.v1');
  });
});

describe('timelineText: temporizador', () => {
  it('diz que o temporizador começou e quando ele vence, no horário de quem vê', () => {
    const started = fakeTimelineEntry({
      type: 'run.timer-started.v1',
      body: { step: 'esperar', dueAt: '2026-12-11T09:00:00Z' },
    });

    expect(timelineText(started)).toMatch(
      /^Temporizador iniciado, vence em \d{2}\/\d{2}\/\d{4},? \d{2}:\d{2}$/,
    );
  });

  it('diz só que o temporizador começou quando o vencimento falta ou não é um instante', () => {
    const missing = fakeTimelineEntry({
      type: 'run.timer-started.v1',
      body: { step: 'esperar' },
    });
    const unreadable = fakeTimelineEntry({
      type: 'run.timer-started.v1',
      body: { dueAt: 'amanhã' },
    });

    expect(timelineText(missing)).toBe('Temporizador iniciado');
    expect(timelineText(unreadable)).toBe('Temporizador iniciado');
  });

  it('diz que o temporizador foi retirado', () => {
    const withdrawn = fakeTimelineEntry({
      type: 'run.timer-withdrawn.v1',
      body: { reason: 'interrupted' },
    });

    expect(timelineText(withdrawn)).toBe('Temporizador retirado');
  });
});

describe('timelineText: sinal', () => {
  it('diz que o sinal foi registrado e qual era o evento', () => {
    const requested = fakeTimelineEntry({
      type: 'run.signal-requested.v1',
      body: { eventName: 'pagamento-confirmado', signalId: 'k-1' },
    });
    const unnamed = fakeTimelineEntry({
      type: 'run.signal-requested.v1',
      body: {},
    });

    expect(timelineText(requested)).toBe(
      'Sinal registrado: pagamento-confirmado',
    );
    expect(timelineText(unnamed)).toBe('Sinal registrado');
  });

  it('diz que a etapa começou a esperar o evento, com o prazo quando o nó tem', () => {
    const waiting = fakeTimelineEntry({
      type: 'run.signal-wait-started.v1',
      body: {
        stepName: 'Aguardar o pagamento',
        eventName: 'pagamento-confirmado',
      },
    });
    const withDeadline = fakeTimelineEntry({
      type: 'run.signal-wait-started.v1',
      body: {
        stepName: 'Aguardar o pagamento',
        eventName: 'pagamento-confirmado',
        dueAt: '2026-12-12T09:00:00Z',
      },
    });

    expect(timelineText(waiting)).toBe(
      'Etapa "Aguardar o pagamento" esperando o evento pagamento-confirmado',
    );
    expect(timelineText(withDeadline)).toMatch(
      /^Etapa "Aguardar o pagamento" esperando o evento pagamento-confirmado, prazo até \d{2}\/\d{2}\/\d{4},? \d{2}:\d{2}$/,
    );
  });

  it('diz que a etapa espera um sinal quando o nó não define o evento', () => {
    const waiting = fakeTimelineEntry({
      type: 'run.signal-wait-started.v1',
      body: { step: 'aguardar', dueAt: 'amanhã' },
    });

    expect(timelineText(waiting)).toBe('Etapa "aguardar" esperando um sinal');
  });

  it('diz por que a espera do sinal foi retirada', () => {
    const interrupted = fakeTimelineEntry({
      type: 'run.signal-wait-withdrawn.v1',
      body: { reason: 'interrupted' },
    });
    const ended = fakeTimelineEntry({
      type: 'run.signal-wait-withdrawn.v1',
      body: { reason: 'path_ended' },
    });
    const unknown = fakeTimelineEntry({
      type: 'run.signal-wait-withdrawn.v1',
      body: { reason: 'outra' },
    });

    expect(timelineText(interrupted)).toBe(
      'Espera do sinal retirada: a etapa foi interrompida por um evento de borda ou pelo prazo',
    );
    expect(timelineText(ended)).toBe(
      'Espera do sinal retirada: o caminho da etapa terminou',
    );
    expect(timelineText(unknown)).toBe('Espera do sinal retirada');
  });

  it('diz por que o sinal foi recusado', () => {
    const closed = fakeTimelineEntry({
      type: 'run.signal-rejected.v1',
      body: { reason: 'run_closed' },
    });
    const notWaiting = fakeTimelineEntry({
      type: 'run.signal-rejected.v1',
      body: { reason: 'activation_not_waiting' },
    });
    const unknown = fakeTimelineEntry({
      type: 'run.signal-rejected.v1',
      body: {},
    });

    expect(timelineText(closed)).toBe(
      'Sinal recusado: a execução já estava encerrada',
    );
    expect(timelineText(notWaiting)).toBe(
      'Sinal recusado: a etapa não esperava mais este evento',
    );
    expect(timelineText(unknown)).toBe('Sinal recusado');
  });
});

describe('timelineText: intervenção', () => {
  it('diz que a etapa precisa de intervenção, com a causa quando o serviço a informa', () => {
    const expired = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { step: 'review', stepName: 'Analisar', cause: 'task-expired' },
    });
    const capacity = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { stepName: 'Analisar', cause: 'capacity-expired' },
    });
    const child = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { stepName: 'Analisar', cause: 'child-failed' },
    });
    const unknown = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { step: 'review', cause: 'outra' },
    });

    expect(timelineText(expired)).toBe(
      'Etapa "Analisar" precisa de intervenção: prazo da tarefa vencido',
    );
    expect(timelineText(capacity)).toBe(
      'Etapa "Analisar" precisa de intervenção: espera por vaga vencida',
    );
    expect(timelineText(child)).toBe(
      'Etapa "Analisar" precisa de intervenção: execução filha com falha',
    );
    expect(timelineText(unknown)).toBe('Etapa "review" precisa de intervenção');
  });

  it('diz o que a resolução fez com a etapa, sem o nome dela, que o fato não traz', () => {
    const resolved = (kind: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.incident-resolved.v1',
          body: { incidentId: 'incident-1', kind },
        }),
      );

    expect(resolved('retry')).toBe('Intervenção resolvida: etapa repetida');
    expect(resolved('skip')).toBe('Intervenção resolvida: etapa pulada');
    expect(resolved('confirm')).toBe(
      'Intervenção resolvida: resultado confirmado',
    );
    expect(resolved('reassign')).toBe(
      'Intervenção resolvida: tarefa reatribuída',
    );
    expect(resolved('outra')).toBe('Intervenção resolvida');
  });

  it('diz o que se pediu quando a resolução é pedida', () => {
    const requested = (kind: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.incident-resolution-requested.v1',
          body: { kind },
        }),
      );

    expect(requested('retry')).toBe(
      'Resolução da intervenção pedida: repetir a etapa',
    );
    expect(requested('reassign')).toBe(
      'Resolução da intervenção pedida: reatribuir a tarefa',
    );
    expect(requested('outra')).toBe('Resolução da intervenção pedida');
  });

  it('diz por que a resolução foi recusada, com a mensagem do motor quando a resolução não vale', () => {
    const rejected = (body: Record<string, unknown>) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.incident-resolution-rejected.v1',
          body,
        }),
      );

    expect(rejected({ reason: 'run_closed' })).toBe(
      'Resolução da intervenção recusada: a execução já estava encerrada',
    );
    expect(rejected({ reason: 'run_paused' })).toBe(
      'Resolução da intervenção recusada: a execução estava pausada',
    );
    expect(rejected({ reason: 'incident_resolved' })).toBe(
      'Resolução da intervenção recusada: a intervenção já tinha sido resolvida',
    );
    expect(
      rejected({ reason: 'invalid_resolution', message: 'Falta o parecer.' }),
    ).toBe('Resolução da intervenção recusada: Falta o parecer.');
    expect(rejected({ reason: 'invalid_resolution' })).toBe(
      'Resolução da intervenção recusada',
    );
    expect(rejected({ reason: 'outra' })).toBe(
      'Resolução da intervenção recusada',
    );
  });

  it('diz por que a intervenção foi retirada', () => {
    const withdrawn = (reason: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.incident-withdrawn.v1',
          body: { reason },
        }),
      );

    expect(withdrawn('interrupted')).toBe(
      'Intervenção retirada: a etapa foi interrompida por um evento de borda ou pelo prazo',
    );
    expect(withdrawn('path_ended')).toBe(
      'Intervenção retirada: o caminho da etapa terminou',
    );
    expect(withdrawn('outra')).toBe('Intervenção retirada');
  });
});

describe('timelineText: espera da execução filha retirada', () => {
  it('diz por que a espera da filha saiu por outro caminho', () => {
    const withdrawn = (reason: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.child-withdrawn.v1',
          body: { activationId: 'token-4', childRunId: 'run-2', reason },
        }),
      );

    expect(withdrawn('interrupted')).toBe(
      'Espera da execução filha retirada: a etapa foi interrompida por um evento de borda ou pelo prazo',
    );
    expect(withdrawn('path_ended')).toBe(
      'Espera da execução filha retirada: o caminho da etapa terminou',
    );
    expect(withdrawn('outra')).toBe('Espera da execução filha retirada');
  });
});

describe('timelineText: execução filha', () => {
  it('diz que a etapa iniciou uma execução filha', () => {
    const started = fakeTimelineEntry({
      type: 'run.child-started.v1',
      body: { step: 'sub-1', stepName: 'Cobrança', childRunId: 'run-2' },
    });
    const unnamed = fakeTimelineEntry({
      type: 'run.child-started.v1',
      body: { step: 'sub-1' },
    });

    expect(timelineText(started)).toBe(
      'Etapa "Cobrança" iniciou uma execução filha',
    );
    expect(timelineText(unnamed)).toBe(
      'Etapa "sub-1" iniciou uma execução filha',
    );
  });

  it('diz como a execução filha acabou', () => {
    const closed = (cause: string) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.child-closed.v1',
          body: { childRunId: 'run-2', cause },
        }),
      );

    expect(closed('completed')).toBe('Execução filha concluída');
    expect(closed('cancelled')).toBe('Execução filha cancelada');
    expect(closed('failed')).toBe('Execução filha falhou');
    expect(closed('outra')).toBe('Execução filha encerrada');
  });
});

describe('timelineText: compensação', () => {
  it('diz que a compensação da etapa começou, com o nome dela', () => {
    const started = fakeTimelineEntry({
      type: 'run.compensation-started.v1',
      body: {
        activationId: 'token-6',
        compensationOf: 'sub/charge',
        stepName: 'Cobrar',
      },
    });
    const unnamed = fakeTimelineEntry({
      type: 'run.compensation-started.v1',
      body: { activationId: 'token-6', compensationOf: 'sub/charge' },
    });

    expect(timelineText(started)).toBe(
      'Compensação da etapa "Cobrar" iniciada',
    );
    expect(timelineText(unnamed)).toBe(
      'Compensação da etapa "sem nome" iniciada',
    );
  });

  it('diz que a compensação terminou', () => {
    const completed = fakeTimelineEntry({
      type: 'run.compensation-completed.v1',
      body: { activationId: 'token-6', compensationOf: 'sub/charge' },
    });

    expect(timelineText(completed)).toBe('Compensação concluída');
  });
});

describe('timelineText: erros', () => {
  const fact = (type: string, body: Readonly<Record<string, unknown>>) =>
    timelineText(fakeTimelineEntry({ type, body }));

  it('diz quem lançou o erro, com o código', () => {
    const text = fact('run.error-thrown.v1', {
      stepName: 'Cobrar',
      errorName: 'Recusado',
      errorCode: 'REC',
      origin: 'activity',
    });

    expect(text).toBe(
      'Erro "Recusado" (código REC) lançado na etapa "Cobrar" pela falha da atividade',
    );
  });

  it('diz o que sabe quando o fato vem sem nome, código ou origem', () => {
    expect(fact('run.error-thrown.v1', { step: 'fim' })).toBe(
      'Erro lançado na etapa "fim"',
    );
    expect(fact('run.error-thrown.v1', {})).toBe(
      'Erro lançado na etapa "sem nome"',
    );
  });

  it('diz a borda que capturou e o erro que sobe', () => {
    expect(
      fact('run.error-caught.v1', {
        stepName: 'Cobrar',
        errorCode: 'REC',
        exceptionName: 'Recusa',
        anyCode: false,
      }),
    ).toBe(
      'Erro de código REC capturado pela borda "Recusa" na etapa "Cobrar", interrompendo a atividade',
    );
    expect(
      fact('run.error-caught.v1', {
        stepName: 'Cobrar',
        errorCode: 'REC',
        exceptionName: 'Falhou',
        anyCode: true,
      }),
    ).toBe(
      'Erro de código REC capturado pela borda "Falhou", que aceita qualquer erro, na etapa "Cobrar", interrompendo a atividade',
    );
    expect(fact('run.error-caught.v1', { step: 'a' })).toBe(
      'Erro capturado pela borda "sem nome" na etapa "a", interrompendo a atividade',
    );
    expect(
      fact('run.error-propagated.v1', { errorName: 'Recusado' }),
    ).toContain('sobe para o processo que chamou');
  });
});
