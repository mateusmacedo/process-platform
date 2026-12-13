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
      'Etapa interrompida por uma exceção ou pelo prazo',
    );
    expect(text('task.withdrawn.v1', { reason: 'path_ended' })).toBe(
      'Etapa fechada: o caminho dela terminou',
    );
    expect(text('task.dispatched.v1', { stepName: 'Revisar' })).toBe(
      'Etapa "Revisar" à espera de uma pessoa',
    );
  });

  it('mostra o tipo do fato que a tela não conhece', () => {
    const unknown = fakeTimelineEntry({ type: 'run.algo-novo.v1' });

    expect(timelineText(unknown)).toBe('run.algo-novo.v1');
  });
});
