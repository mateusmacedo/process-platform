import {
  fakeActivityFailedIncident,
  fakeUncertainEffectIncident,
} from '@/shared/api/run-activity-fake';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import {
  incidentCauseText,
  resolutionHelp,
  resolutionLabel,
} from './incident-text';

describe('incidentCauseText', () => {
  it('mantém a frase das causas que já existiam', () => {
    expect(incidentCauseText(fakeIncident({ cause: 'task-expired' }))).toBe(
      'O prazo da tarefa venceu sem decisão.',
    );
  });

  it('diz que a atividade falhou, com o motivo do segredo que falta', () => {
    expect(incidentCauseText(fakeActivityFailedIncident())).toBe(
      'A atividade automática falhou e não será repetida sozinha. A conexão não tem o segredo configurado.',
    );
  });

  it('diz o motivo do destino recusado', () => {
    const incident = fakeActivityFailedIncident({
      detail: { code: 'invalid_destination' },
    });

    expect(incidentCauseText(incident)).toBe(
      'A atividade automática falhou e não será repetida sozinha. O destino da conexão foi recusado.',
    );
  });

  it('diz o motivo da recusa do destino, escrita pelo painel mesmo com a mensagem do worker', () => {
    const incident = fakeActivityFailedIncident({
      detail: {
        code: 'http_client_error',
        message: 'O destino recusou a chamada com HTTP 404.',
      },
    });

    expect(incidentCauseText(incident)).toBe(
      'A atividade automática falhou e não será repetida sozinha. O destino da conexão recusou a chamada (resposta 4xx).',
    );
  });

  it('usa a mensagem do worker para um código que o painel não conhece', () => {
    const incident = fakeActivityFailedIncident({
      detail: { code: 'novo_codigo', message: 'O e-mail foi rejeitado.' },
    });

    expect(incidentCauseText(incident)).toBe(
      'A atividade automática falhou e não será repetida sozinha. O e-mail foi rejeitado.',
    );
  });

  it('diz só que a atividade falhou quando não há motivo', () => {
    const noDetail = fakeActivityFailedIncident({ detail: undefined });
    const unknownCode = fakeActivityFailedIncident({
      detail: { code: 'novo_codigo' },
    });

    const generic =
      'A atividade automática falhou e não será repetida sozinha.';
    expect(incidentCauseText(noDetail)).toBe(generic);
    expect(incidentCauseText(unknownCode)).toBe(generic);
  });

  it('diz que não se sabe se o efeito aconteceu e manda conferir no destino', () => {
    expect(incidentCauseText(fakeUncertainEffectIncident())).toBe(
      'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
    );
  });

  it('não repete o motivo na origem do efeito incerto', () => {
    const incident = fakeUncertainEffectIncident({
      detail: { code: 'secret_missing' },
    });

    expect(incidentCauseText(incident)).toBe(
      'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
    );
  });
});

describe('resolutionHelp, atividade', () => {
  it('diz que repetir a atividade que falhou é uma nova tentativa', () => {
    expect(resolutionHelp({ kind: 'retry', cause: 'activity-failed' })).toBe(
      'A atividade é chamada de novo, como uma nova tentativa do efeito.',
    );
  });

  it('avisa que repetir o efeito incerto pode repetir o efeito', () => {
    const help = resolutionHelp({ kind: 'retry', cause: 'uncertain-effect' });

    expect(help).toContain('pode repetir o efeito');
    expect(help).toContain('Confira no destino antes');
  });

  it('diz de onde vem o resultado do efeito incerto no confirmar', () => {
    expect(resolutionHelp({ kind: 'confirm', cause: 'uncertain-effect' })).toBe(
      'A etapa conclui com o resultado que o destino registrou, que você informa aqui.',
    );
  });

  it('diz que confirmar a atividade que falhou a conclui como se tivesse dado certo', () => {
    expect(resolutionHelp({ kind: 'confirm', cause: 'activity-failed' })).toBe(
      'A etapa conclui com o resultado que você informar, como se a atividade tivesse dado certo.',
    );
  });

  it('mantém a ajuda do confirmar nas causas que já existiam', () => {
    expect(resolutionHelp({ kind: 'confirm', cause: 'task-expired' })).toBe(
      'A etapa conclui com os valores que você informar.',
    );
  });
});

describe('script que falhou', () => {
  const code = 'script_error';

  it('diz que foi o script, com o motivo do serviço', () => {
    const message = 'O dado "desconto" não existe.';
    const incident = fakeIncident({
      cause: 'activity-failed',
      detail: { code, message },
    });

    expect(incidentCauseText(incident)).toBe(
      `O script da etapa falhou. ${message}`,
    );
  });

  it('explica que repetir usa os mesmos dados e que o resultado pode ser informado', () => {
    const cause = 'activity-failed';

    expect(resolutionHelp({ kind: 'retry', cause, code })).toBe(
      'O script roda de novo com os mesmos dados. Se o problema está no script, informe o resultado ou pule a etapa.',
    );
    expect(resolutionHelp({ kind: 'confirm', cause, code })).toBe(
      'A etapa conclui com o resultado que você informar, no lugar do que o script devolveria.',
    );
  });
});

describe('ciclo que passou do máximo de voltas', () => {
  it('mostra a mensagem do serviço e, sem ela, a frase da causa', () => {
    const message = 'O ciclo passou 100 vezes por "Voltar" sem seguir adiante.';

    expect(
      incidentCauseText(
        fakeIncident({ cause: 'cycle-limit', detail: { message } }),
      ),
    ).toBe(message);
    expect(incidentCauseText(fakeIncident({ cause: 'cycle-limit' }))).toBe(
      'O ciclo passou do máximo de voltas sem seguir adiante.',
    );
  });

  it('chama o repetir de continuar o ciclo e diz que a contagem recomeça', () => {
    const retry = { kind: 'retry', cause: 'cycle-limit' } as const;

    expect(resolutionLabel(retry)).toBe('Continuar o ciclo');
    expect(resolutionHelp(retry)).toContain('A contagem de voltas recomeça');
  });
});

describe('erro sem captura e falha do efeito incerto', () => {
  it('mostra a mensagem do erro com o código', () => {
    const incident = fakeIncident({
      cause: 'unhandled-error',
      detail: { code: 'REC', message: 'O erro "Recusado" não foi capturado.' },
    });

    expect(incidentCauseText(incident)).toBe(
      'O erro "Recusado" não foi capturado. Código: REC.',
    );
  });

  it('usa a frase da causa sem detalhe', () => {
    expect(
      incidentCauseText(fakeIncident({ cause: 'unhandled-error' })),
    ).not.toBe('');
  });

  it('explica o fim do caminho e o registro da falha', () => {
    expect(
      resolutionHelp({ kind: 'confirm', cause: 'unhandled-error' }),
    ).toContain('cancele a execução');
    expect(
      resolutionHelp({ kind: 'fail', cause: 'uncertain-effect' }),
    ).toContain('effect_uncertain');
    expect(resolutionHelp({ kind: 'retry', cause: 'unhandled-error' })).toBe(
      'A etapa abre de novo.',
    );
  });

  it('chama o confirmar do erro sem captura de encerrar o caminho', () => {
    expect(resolutionLabel({ kind: 'confirm', cause: 'unhandled-error' })).toBe(
      'Encerrar o caminho',
    );
    expect(resolutionLabel({ kind: 'fail', cause: 'uncertain-effect' })).toBe(
      'Registrar como falha',
    );
  });
});

describe('origem da etapa que se repete', () => {
  it('diz que a origem da repetição não se calculou, com o que o serviço explica', () => {
    const message = 'A expressão precisa resultar em uma lista.';

    expect(
      incidentCauseText(
        fakeIncident({ cause: 'repetition-input', detail: { message } }),
      ),
    ).toBe(
      'O processo não conseguiu calcular quantas instâncias a etapa abre. A expressão precisa resultar em uma lista.',
    );
    expect(incidentCauseText(fakeIncident({ cause: 'repetition-input' }))).toBe(
      'O processo não conseguiu calcular quantas instâncias a etapa abre.',
    );
  });

  it('diz que repetir calcula de novo a origem da repetição', () => {
    expect(
      resolutionHelp({ kind: 'retry', cause: 'repetition-input' }),
    ).toContain('calcula de novo quantas instâncias abrir');
  });
});
