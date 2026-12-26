import type { RunActivation, RunData } from '@/shared/api/run-contract';

/** As atividades avulsas abertas da execução, na ordem em que o serviço as devolve. */
export function adHocActivations(run: RunData): readonly RunActivation[] {
  return run.activations.filter((item) => item.adHoc === true);
}
