/** A corrida de uma Decisão por evento, em palavras: as mesmas na simulação, na linha do tempo e no diagrama. */

/** "seguiu por Resposta chegou, o primeiro evento a ocorrer". */
export function raceWonText(winner: string): string {
  return `seguiu por ${winner}, o primeiro evento a ocorrer`;
}

/** As esperas que o vencedor fechou; vazio quando ele esperava sozinho. */
export function raceLostDetails(lost: readonly string[]): readonly string[] {
  if (lost.length === 0) {
    return [];
  }
  const verb = lost.length === 1 ? 'Saiu' : 'Saíram';
  return [`${verb} da espera: ${lost.join(', ')}.`];
}

/** O que se diz na etapa que saiu da espera. */
export function raceLossText(winner: string): string {
  return `${winner} ocorreu primeiro`;
}
