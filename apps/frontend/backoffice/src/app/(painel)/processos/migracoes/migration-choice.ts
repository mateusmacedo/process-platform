import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';

/** O processo e as duas versões escolhidas para a migração. */
export interface MigrationSelection {
  readonly processId: string;
  readonly fromVersion: number;
  readonly toVersion: number;
}

/** Só os processos que já têm versão publicada podem ser migrados. */
export function publishedProcesses(
  processes: readonly ProcessSummary[],
): ProcessSummary[] {
  return processes.filter((process) => process.lastVersion !== null);
}

export function sortedByNumber(
  versions: readonly VersionSummary[],
): VersionSummary[] {
  return [...versions].sort((a, b) => a.number - b.number);
}

/** A versão de destino é sempre ativa e diferente da origem. */
export function targetVersionsOf(
  versions: readonly VersionSummary[],
  fromVersion: number | null,
): VersionSummary[] {
  return sortedByNumber(versions).filter(
    (version) => version.active && version.number !== fromVersion,
  );
}

export function isValidSelection(
  selection: Partial<MigrationSelection>,
): selection is MigrationSelection {
  return (
    selection.processId !== undefined &&
    selection.processId !== '' &&
    selection.fromVersion !== undefined &&
    selection.toVersion !== undefined &&
    selection.fromVersion !== selection.toVersion
  );
}
