import { type InWorkspace, segment, workspacePath } from './board-routes';

export interface OnRun extends InWorkspace {
  readonly runId: string;
}

/** O caminho das execuções do workspace no BFF. */
export function runsPath(on: InWorkspace): string {
  return `${workspacePath(on)}/runs`;
}

/** O caminho de uma execução no BFF. */
export function runPath(on: OnRun): string {
  return `${runsPath(on)}/${segment(on.runId)}`;
}
