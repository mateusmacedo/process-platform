import {
  type ActivityCompletion,
  type ActivityFailure,
  type ActivityWithdrawal,
  completeActivity,
  failActivity,
  withdrawActivity,
} from './activity-ends';
import type { IncidentRecord } from './records';
import type { ExecutionWorld } from './world';

/**
 * As atividades automáticas do `run` simulado, que o teste termina sem passar pela tela, como o worker e o
 * interpretador fariam. A atividade começa pelo roteiro (`wait: { kind: 'activity' }`); o id da ativação sai de
 * `runs.activationIdOf`.
 */
export class RunActivities {
  private readonly world: ExecutionWorld;

  constructor(world: ExecutionWorld) {
    this.world = world;
  }

  /** O worker devolveu a saída (`run.activity-completed.v1`): os valores vão aos dados da etapa, e a execução anda. */
  complete(completion: ActivityCompletion): void {
    completeActivity({ ...completion, world: this.world });
  }

  /**
   * O worker desistiu (`activity-failed`, com o código e a mensagem dele) ou não se sabe se o efeito aconteceu
   * (`uncertain-effect`): a etapa para no incidente, que a tela "Intervenções" resolve.
   */
  fail(failure: ActivityFailure): IncidentRecord {
    return failActivity({ ...failure, world: this.world });
  }

  /** A etapa saiu por outro caminho (`path_ended`) ou foi interrompida (`interrupted`): `run.activity-withdrawn.v1`. */
  withdraw(withdrawal: ActivityWithdrawal): void {
    withdrawActivity({ ...withdrawal, world: this.world });
  }
}
