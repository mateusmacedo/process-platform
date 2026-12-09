import type { ProcessSummary } from '@/shared/api/process-contract';

import { processStatus } from './process-status';

function summary(overrides: Partial<ProcessSummary>): ProcessSummary {
  return {
    id: 'p-1',
    name: 'Compras',
    description: null,
    archived: false,
    draftRevision: { id: 'r-2', number: 2 },
    lastVersion: null,
    updatedAt: '2026-12-01T10:00:00.000Z',
    revision: 1,
    ...overrides,
  };
}

describe('processStatus', () => {
  it('é rascunho enquanto o processo não tem versão publicada', () => {
    expect(processStatus({ process: summary({}) })).toEqual({
      kind: 'draft',
      label: 'Rascunho',
    });
  });

  it('diz a versão publicada quando o rascunho é o que virou versão', () => {
    const process = summary({ lastVersion: 1 });

    expect(
      processStatus({ process, latest: { version: 1, sourceRevision: 'r-2' } }),
    ).toEqual({ kind: 'published', label: 'Publicada v1' });
  });

  it('avisa as alterações não publicadas quando o rascunho passou da revisão da versão', () => {
    const process = summary({ lastVersion: 1 });

    expect(
      processStatus({ process, latest: { version: 1, sourceRevision: 'r-1' } }),
    ).toEqual({
      kind: 'changed',
      label: 'Publicada v1, com alterações não publicadas',
    });
  });

  it('não afirma alterações enquanto a última versão não foi lida ou é de outro número', () => {
    const process = summary({ lastVersion: 2 });

    expect(processStatus({ process })).toEqual({
      kind: 'published',
      label: 'Publicada v2',
    });
    expect(
      processStatus({ process, latest: { version: 1, sourceRevision: 'r-1' } }),
    ).toEqual({ kind: 'published', label: 'Publicada v2' });
  });
});
