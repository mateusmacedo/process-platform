import {
  FAKE_ACTIVITY_TITLE,
  fakeActivityActivation,
} from '@/shared/api/run-activity-fake';
import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import {
  activityActivations,
  activityRunningText,
  activityTitleOf,
  activityWaitOf,
} from './activity-text';
import { timelineText } from './timeline-text';

describe('activityTitleOf', () => {
  it('usa o título que o serviço informa', () => {
    expect(activityTitleOf(fakeActivityActivation())).toBe(FAKE_ACTIVITY_TITLE);
  });

  it('chama de "Atividade automática" a etapa que não traz o título', () => {
    const untitled = fakeActivityActivation({ activityTitle: undefined });

    expect(activityTitleOf(untitled)).toBe('Atividade automática');
  });
});

describe('activityRunningText', () => {
  it('diz o que a etapa executa, com o título da atividade', () => {
    expect(activityRunningText(fakeActivityActivation())).toBe(
      'Executando: Requisição HTTP',
    );
  });

  it('diz "Executando: Atividade automática" sem o título', () => {
    const untitled = fakeActivityActivation({ activityTitle: undefined });

    expect(activityRunningText(untitled)).toBe(
      'Executando: Atividade automática',
    );
  });
});

describe('activityWaitOf', () => {
  it('guarda a ativação e o título para o painel do bloco', () => {
    expect(activityWaitOf(fakeActivityActivation())).toEqual({
      activationId: 'token-5',
      title: FAKE_ACTIVITY_TITLE,
    });
  });
});

describe('activityActivations', () => {
  it('separa as etapas que esperam uma atividade das demais', () => {
    const run = fakeRun({
      activations: [
        fakeActivityActivation(),
        fakeActivityActivation({ activationId: 'token-6', step: 'activity-2' }),
        {
          activationId: 'token-1',
          taskId: 'run-1.a-1',
          step: 'step-1',
          stepName: 'Revisar contrato',
          waiting: 'person',
          milestone: null,
        },
      ],
    });

    expect(activityActivations(run).map((item) => item.step)).toEqual([
      'activity-1',
      'activity-2',
    ]);
  });
});

describe('timelineText: atividade', () => {
  it('diz a atividade iniciada com o título e a conexão', () => {
    const started = fakeTimelineEntry({
      type: 'run.activity-started.v1',
      body: {
        activityTitle: 'Enviar e-mail',
        connectionName: 'Caixa de aviso',
      },
    });

    expect(timelineText(started)).toBe(
      'Atividade iniciada: Enviar e-mail (Caixa de aviso)',
    );
  });

  it('diz a atividade iniciada só com o título ou só com a conexão', () => {
    const onlyTitle = fakeTimelineEntry({
      type: 'run.activity-started.v1',
      body: { activityTitle: 'Enviar e-mail' },
    });
    const onlyConnection = fakeTimelineEntry({
      type: 'run.activity-started.v1',
      body: { connectionName: 'Caixa de aviso' },
    });

    expect(timelineText(onlyTitle)).toBe('Atividade iniciada: Enviar e-mail');
    expect(timelineText(onlyConnection)).toBe(
      'Atividade iniciada (Caixa de aviso)',
    );
  });

  it('diz só que a atividade começou quando o fato não traz nada', () => {
    const bare = fakeTimelineEntry({
      type: 'run.activity-started.v1',
      body: {},
    });

    expect(timelineText(bare)).toBe('Atividade iniciada');
  });

  it('diz a atividade concluída com o resumo do efeito', () => {
    const completed = fakeTimelineEntry({
      type: 'run.activity-completed.v1',
      body: { summary: 'HTTP 201' },
    });

    expect(timelineText(completed)).toBe('Atividade concluída: HTTP 201');
  });

  it('diz só que a atividade concluiu quando o fato não traz o resumo', () => {
    const bare = fakeTimelineEntry({
      type: 'run.activity-completed.v1',
      body: { summary: '  ' },
    });

    expect(timelineText(bare)).toBe('Atividade concluída');
  });

  it('diz a atividade retirada porque a etapa saiu por outro caminho', () => {
    const withdrawn = fakeTimelineEntry({
      type: 'run.activity-withdrawn.v1',
      body: { runId: 'run-1', activationId: 'token-5', reason: 'path_ended' },
    });

    expect(timelineText(withdrawn)).toBe(
      'Atividade retirada: a etapa saiu por outro caminho',
    );
  });

  it('diz a atividade interrompida', () => {
    const withdrawn = fakeTimelineEntry({
      type: 'run.activity-withdrawn.v1',
      body: { runId: 'run-1', activationId: 'token-5', reason: 'interrupted' },
    });

    expect(timelineText(withdrawn)).toBe('Atividade interrompida');
  });

  it('diz só que a atividade foi retirada quando o motivo é desconhecido', () => {
    const withdrawn = fakeTimelineEntry({
      type: 'run.activity-withdrawn.v1',
      body: { reason: 'outro' },
    });

    expect(timelineText(withdrawn)).toBe('Atividade retirada');
  });

  it('diz a origem da intervenção de atividade na abertura do incidente', () => {
    const failed = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { stepName: 'Avisar', cause: 'activity-failed' },
    });
    const uncertain = fakeTimelineEntry({
      type: 'run.incident-opened.v1',
      body: { stepName: 'Avisar', cause: 'uncertain-effect' },
    });

    expect(timelineText(failed)).toBe(
      'Etapa "Avisar" precisa de intervenção: atividade automática com falha',
    );
    expect(timelineText(uncertain)).toBe(
      'Etapa "Avisar" precisa de intervenção: efeito da atividade incerto',
    );
  });
});
