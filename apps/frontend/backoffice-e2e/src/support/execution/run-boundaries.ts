import {
  type BoundaryFiring,
  fireBoundary,
  type ThrownFailure,
  throwFailure,
} from './boundary-firing';
import { type CaughtSignal, catchSignal } from './boundary-signals';
import type { ExecutionWorld } from './world';

/**
 * Os eventos de borda do `run` simulado que não passam pela tela: o tempo que vence, a falha da atividade que uma borda
 * captura e o sinal que outro processo lança. O relógio começa pelo roteiro (`boundaryClocks`).
 */
export class RunBoundaries {
  private readonly world: ExecutionWorld;

  constructor(world: ExecutionWorld) {
    this.world = world;
  }

  /** O tempo da borda venceu (`run.boundary-triggered.v1`). */
  fire(firing: BoundaryFiring): void {
    fireBoundary({ ...firing, world: this.world });
  }

  /** A atividade desistiu com um código que uma borda captura (`run.error-caught.v1`), e nenhum incidente abre. */
  throwFailure(failure: ThrownFailure): void {
    throwFailure({ ...failure, world: this.world });
  }

  /** O sinal chegou à borda que o escuta (`run.signal-caught.v1`). */
  catchSignal(caught: CaughtSignal): void {
    catchSignal({ ...caught, world: this.world });
  }
}
