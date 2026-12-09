import type { ProcessSummary } from '@/shared/api/process-contract';

export type ProcessStatusKind = 'draft' | 'published' | 'changed';

/** Situação de um processo, pelo que está gravado: o que ainda não foi salvo não entra. */
export interface ProcessStatus {
  readonly kind: ProcessStatusKind;
  /** Texto em PT-BR, que diz a situação sem depender da cor do selo. */
  readonly label: string;
}

export interface ProcessStatusParams {
  readonly process: ProcessSummary;
  /** A última versão publicada, quando já foi lida; sem ela, o processo publicado conta como sem alterações. */
  readonly latest?: {
    readonly version: number;
    readonly sourceRevision: string;
  };
}

export function processStatus(params: ProcessStatusParams): ProcessStatus {
  const { process, latest } = params;
  if (process.lastVersion === null) {
    return { kind: 'draft', label: 'Rascunho' };
  }
  const published = `Publicada v${process.lastVersion}`;
  const changed =
    latest !== undefined &&
    latest.version === process.lastVersion &&
    latest.sourceRevision !== process.draftRevision.id;
  if (changed) {
    return {
      kind: 'changed',
      label: `${published}, com alterações não publicadas`,
    };
  }
  return { kind: 'published', label: published };
}
