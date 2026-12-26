import {
  type TerminationCounts,
  terminationDetails,
  terminationReach,
  terminationText,
} from './termination-text';

const NOTHING: TerminationCounts = {
  steps: 0,
  items: 0,
  activities: 0,
  arrivals: 0,
};

describe('terminationText', () => {
  it('diz até onde o término chegou', () => {
    expect(terminationText({ end: 'Recusado', scope: undefined })).toBe(
      'Recusado: término, encerrou tudo no processo.',
    );
    expect(terminationText({ end: 'Recusado', scope: 'Conferência' })).toBe(
      'Recusado: término, encerrou tudo no subprocesso Conferência.',
    );
    expect(terminationReach('Conferência')).toBe('no subprocesso Conferência');
  });
});

describe('terminationDetails', () => {
  it('conta o que saiu, uma frase por tipo', () => {
    expect(
      terminationDetails({ steps: 2, items: 3, activities: 2, arrivals: 2 }),
    ).toEqual([
      '2 etapas abertas foram encerradas.',
      '3 itens do "para cada" foram cancelados.',
      '2 caminhos que estavam a caminho da próxima etapa não seguiram.',
      '2 atividades automáticas em curso foram canceladas, e o efeito delas pode ter ocorrido.',
    ]);
  });

  it('fala no singular de uma coisa só', () => {
    expect(
      terminationDetails({ steps: 1, items: 1, activities: 1, arrivals: 1 }),
    ).toEqual([
      '1 etapa aberta foi encerrada.',
      '1 item do "para cada" foi cancelado.',
      '1 caminho que estava a caminho da próxima etapa não seguiu.',
      '1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.',
    ]);
  });

  it('avisa do efeito possível só quando havia atividade em curso', () => {
    expect(terminationDetails({ ...NOTHING, steps: 1 })).toEqual([
      '1 etapa aberta foi encerrada.',
    ]);
  });

  it('sem nada aberto, diz isso', () => {
    expect(terminationDetails(NOTHING)).toEqual(['Nada mais estava aberto.']);
  });
});
