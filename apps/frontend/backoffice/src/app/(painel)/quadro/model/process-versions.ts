import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';
import type { ProcessRun } from '@/shared/process/run';

/** Um processo que um card pode começar a seguir: o publicado e em uso, na última versão ativa. */
export interface StartableProcess {
  readonly definitionId: string;
  readonly version: number;
  readonly name: string;
}

/** Os processos em uso que já têm versão publicada: só deles vale ler as versões para saber qual inicia. */
export function publishedProcesses(
  processes: readonly ProcessSummary[],
): readonly ProcessSummary[] {
  return processes.filter(
    (process) => !process.archived && process.lastVersion !== null,
  );
}

/** O número da última versão ativa; `null` quando nenhuma está ativa. */
export function lastActiveVersion(
  versions: readonly VersionSummary[],
): number | null {
  let last: number | null = null;
  for (const version of versions) {
    if (version.active && (last === null || version.number > last)) {
      last = version.number;
    }
  }
  return last;
}

export interface StartableParams {
  readonly processes: readonly ProcessSummary[];
  /** As versões de cada processo publicado, pelo id dele. */
  readonly versions: ReadonlyMap<string, readonly VersionSummary[]>;
}

/**
 * Processos que um card pode começar a seguir: os publicados e não arquivados, cada um na última versão ativa. Versão
 * desativada não inicia: o processo cuja última versão foi desativada começa pela anterior, e o que não tem versão
 * ativa fica de fora. O roteiro da versão é lido do serviço quando o card começa, e não a cada lista.
 */
export function startableProcesses(
  params: StartableParams,
): readonly StartableProcess[] {
  const startable: StartableProcess[] = [];
  for (const process of publishedProcesses(params.processes)) {
    const version = lastActiveVersion(params.versions.get(process.id) ?? []);
    if (version !== null) {
      startable.push({
        definitionId: process.id,
        version,
        name: process.name,
      });
    }
  }
  return startable;
}

export interface LaterVersionParams {
  readonly processes: readonly ProcessSummary[];
  /** Execução que segue a versão em que começou. */
  readonly run: Pick<ProcessRun, 'definitionId' | 'version'>;
}

/**
 * O processo da execução quando ele pode ter versão mais nova que a dela: está na lista, não foi arquivado e a última
 * versão publicada (ativa ou não) é maior que a da execução. Só dele vale ler as versões para saber se alguma está ativa.
 */
export function processWithLaterVersion(
  params: LaterVersionParams,
): ProcessSummary | undefined {
  const { processes, run } = params;
  const process = processes.find((item) => item.id === run.definitionId);
  if (!process || process.archived || process.lastVersion === null) {
    return undefined;
  }
  return process.lastVersion > run.version ? process : undefined;
}

export interface NewerVersionParams {
  /** As versões do processo da execução. */
  readonly versions: readonly VersionSummary[];
  readonly run: Pick<ProcessRun, 'version'>;
}

/**
 * Número da última versão ativa quando é mais nova que a da execução; `undefined` quando a execução está na última
 * ativa, ou quando as mais novas foram desativadas.
 */
export function newerVersion(params: NewerVersionParams): number | undefined {
  const { versions, run } = params;
  const last = lastActiveVersion(versions);
  return last !== null && last > run.version ? last : undefined;
}
