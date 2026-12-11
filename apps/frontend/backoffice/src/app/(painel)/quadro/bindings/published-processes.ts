import type { VersionSummary } from '@/shared/api/process-contract';

/** Um processo publicado, com as versões dele, da mais nova para a mais antiga. */
export interface PublishedProcess {
  readonly id: string;
  readonly name: string;
  readonly versions: readonly VersionSummary[];
}

/** As versões que aceitam novos inícios, da mais nova para a mais antiga. */
export function activeVersions(
  process: PublishedProcess,
): readonly VersionSummary[] {
  return process.versions.filter((version) => version.active);
}

/** Os processos com ao menos uma versão ativa: os que podem ser vinculados. */
export function bindableProcesses(
  processes: readonly PublishedProcess[],
): readonly PublishedProcess[] {
  return processes.filter((process) => activeVersions(process).length > 0);
}

/** O número da versão ativa mais nova; `0` quando nenhuma está ativa. */
export function latestActiveVersion(process: PublishedProcess): number {
  return activeVersions(process).at(0)?.number ?? 0;
}
