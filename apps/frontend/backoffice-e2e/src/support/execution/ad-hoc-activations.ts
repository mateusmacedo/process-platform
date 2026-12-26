import type { ActivationRecord, RunRecord } from './records';

/** A atividade avulsa não tem bloco no desenho: o endereço dela é a própria ativação (`ad-hoc-<n>`), como no `run`. */
export function isAdHoc({ activationId, step }: ActivationRecord): boolean {
  return step === activationId;
}

/** As atividades avulsas abertas, que passam de uma parada do roteiro para a outra. */
export function adHocOf(run: RunRecord): readonly ActivationRecord[] {
  return run.activations.filter(isAdHoc);
}

/** A parada terminou: do desenho não resta etapa em curso, e a avulsa aberta não a segura. */
export function isStopDone(activations: readonly ActivationRecord[]): boolean {
  return activations.every(isAdHoc);
}
