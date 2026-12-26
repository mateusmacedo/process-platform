import { fakeTimelineEntry } from '@/shared/api/run-api-fake';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import {
  clockResolutionText,
  isBoundaryClockCause,
  recordedClockResolution,
} from './boundary-incident-text';
import {
  incidentCauseText,
  resolutionHelp,
  resolutionLabel,
} from './incident-text';
import { timelineText } from './timeline-text';

const SERVICE_MESSAGE =
  'O histórico da execução no motor está perto do limite e não pode recomeçar agora: a etapa "Avisar" tem uma atividade em andamento.';

describe('isBoundaryClockCause', () => {
  it('separa a intervenção da repetição da que parou a etapa', () => {
    expect(isBoundaryClockCause('history-limit')).toBe(true);
    expect(isBoundaryClockCause('timer-not-evaluated')).toBe(true);
    expect(isBoundaryClockCause('task-expired')).toBe(false);
  });
});

describe('a causa da intervenção da repetição', () => {
  it('é a mensagem do serviço, que já diz o que parou e o que segue valendo', () => {
    const incident = fakeIncident({
      cause: 'history-limit',
      detail: { code: 'history-limit', message: SERVICE_MESSAGE },
    });

    expect(incidentCauseText(incident)).toBe(SERVICE_MESSAGE);
  });

  it('é a frase do painel quando o serviço não manda mensagem', () => {
    expect(
      incidentCauseText(
        fakeIncident({
          cause: 'history-limit',
          detail: { code: 'history-limit' },
        }),
      ),
    ).toBe(
      'Um evento de borda parou de se repetir: o histórico desta execução está perto do limite. A atividade continua.',
    );
    expect(
      incidentCauseText(fakeIncident({ cause: 'timer-not-evaluated' })),
    ).toBe(
      'A repetição de um evento de borda não pôde ser calculada, e ele não vai disparar. A atividade continua.',
    );
  });
});

describe('clockResolutionText', () => {
  it('fala da repetição, e não da etapa, ao tentar de novo', () => {
    const params = { kind: 'retry', cause: 'history-limit' } as const;

    expect(resolutionLabel(params)).toBe('Tentar repetir de novo');
    expect(resolutionHelp(params)).toBe(
      'O processo confere outra vez se o evento de borda pode voltar a se repetir. A atividade não é refeita.',
    );
  });

  it('diz que a atividade segue ao deixar o evento de borda de lado', () => {
    const params = { kind: 'skip', cause: 'timer-not-evaluated' } as const;

    expect(resolutionLabel(params)).toBe('Seguir sem o evento de borda');
    expect(resolutionHelp(params)).toBe(
      'O evento de borda não dispara, e a atividade segue como está.',
    );
  });

  it('não muda as outras intervenções nem as outras resoluções', () => {
    expect(
      clockResolutionText({ kind: 'retry', cause: 'task-expired' }),
    ).toBeUndefined();
    expect(
      clockResolutionText({ kind: 'reassign', cause: 'history-limit' }),
    ).toBeUndefined();
  });
});

describe('recordedClockResolution', () => {
  it('reconhece a intervenção da repetição pelo id da ativação', () => {
    expect(
      recordedClockResolution({ activationId: 'boundary-inc-1', kind: 'skip' })
        ?.done,
    ).toBe('a atividade segue sem o evento de borda');
  });

  it('fica de fora com outra ativação, sem ativação ou sem resolução', () => {
    expect(
      recordedClockResolution({ activationId: 'token-1', kind: 'skip' }),
    ).toBeUndefined();
    expect(recordedClockResolution({ kind: 'skip' })).toBeUndefined();
    expect(
      recordedClockResolution({ activationId: 'boundary-inc-1' }),
    ).toBeUndefined();
  });

  it('dá à linha do tempo a abertura, o pedido e o fim da intervenção', () => {
    const recorded = (type: string, body: Record<string, unknown>) =>
      timelineText(fakeTimelineEntry({ type, body }));
    const aboutClock = { activationId: 'boundary-inc-1', kind: 'retry' };

    expect(
      recorded('run.incident-opened.v1', {
        stepName: 'Analisar pedido',
        cause: 'history-limit',
      }),
    ).toBe(
      'Etapa "Analisar pedido" precisa de intervenção: repetição do evento de borda parada, com o histórico da execução perto do limite',
    );
    expect(recorded('run.incident-resolution-requested.v1', aboutClock)).toBe(
      'Resolução da intervenção pedida: tentar de novo a repetição do evento de borda',
    );
    expect(recorded('run.incident-resolved.v1', aboutClock)).toBe(
      'Intervenção resolvida: repetição do evento de borda tentada de novo',
    );
  });
});
