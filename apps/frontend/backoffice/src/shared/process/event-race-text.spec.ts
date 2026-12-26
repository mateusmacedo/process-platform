import { raceLossText, raceLostDetails, raceWonText } from './event-race-text';

describe('corrida da Decisão por evento', () => {
  it('diz quem ocorreu primeiro e quem saiu da espera', () => {
    expect(raceWonText('Resposta')).toBe(
      'seguiu por Resposta, o primeiro evento a ocorrer',
    );
    expect(raceLossText('Resposta')).toBe('Resposta ocorreu primeiro');
    expect(raceLostDetails([])).toEqual([]);
    expect(raceLostDetails(['Prazo'])).toEqual(['Saiu da espera: Prazo.']);
    expect(raceLostDetails(['Prazo', 'Recusa'])).toEqual([
      'Saíram da espera: Prazo, Recusa.',
    ]);
  });
});
