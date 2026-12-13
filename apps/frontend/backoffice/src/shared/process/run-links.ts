/** Parâmetro do endereço com a execução que o diagrama mostra: `?run=<runId>`. */
export const RUN_PARAM = 'run';

/** Endereço da página das execuções: sem uma execução no endereço, ela mostra a lista. */
export const RUNS_HREF = '/processos/execucao';

/** O diagrama da execução, na tela de execuções (ADR 0017). */
export function runDiagramHref(runId: string): string {
  const query = new URLSearchParams({ [RUN_PARAM]: runId });
  return `${RUNS_HREF}?${query.toString()}`;
}

/** A tela "Intervenções": as etapas que pararam e esperam uma pessoa resolver. */
export const INCIDENTS_HREF = '/processos/intervencoes';
