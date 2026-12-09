import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';

import {
  lastActiveVersion,
  newerVersion,
  processWithLaterVersion,
  publishedProcesses,
  startableProcesses,
} from './process-versions';

function summary(overrides: Partial<ProcessSummary>): ProcessSummary {
  return {
    id: 'p1',
    name: 'Atendimento',
    description: null,
    archived: false,
    draftRevision: { id: 'r-1', number: 1 },
    lastVersion: null,
    updatedAt: '2026-12-01T10:00:00.000Z',
    revision: 1,
    ...overrides,
  };
}

function version(number: number, active = true): VersionSummary {
  return {
    number,
    hash: `h-${number}`,
    sourceRevision: `r-${number}`,
    author: 'Ana',
    at: '2026-12-01T10:00:00.000Z',
    active,
  };
}

describe('publishedProcesses', () => {
  it('fica com os processos em uso que têm versão publicada', () => {
    const processes = [
      summary({ id: 'p1', lastVersion: null }),
      summary({ id: 'p2', lastVersion: 2, archived: true }),
      summary({ id: 'p3', lastVersion: 1 }),
    ];

    expect(publishedProcesses(processes).map((item) => item.id)).toEqual([
      'p3',
    ]);
  });
});

describe('lastActiveVersion', () => {
  it('devolve o maior número entre as versões ativas, em qualquer ordem', () => {
    expect(lastActiveVersion([version(2), version(3), version(1)])).toBe(3);
  });

  it('pula a última versão quando ela foi desativada', () => {
    expect(lastActiveVersion([version(1), version(2), version(3, false)])).toBe(
      2,
    );
  });

  it('devolve nulo sem versão ativa', () => {
    expect(lastActiveVersion([version(1, false)])).toBeNull();
    expect(lastActiveVersion([])).toBeNull();
  });
});

describe('startableProcesses', () => {
  it('oferece os processos publicados, cada um na última versão ativa', () => {
    const processes = [
      summary({ id: 'p1', name: 'Atendimento', lastVersion: 1 }),
      summary({ id: 'p2', name: 'Compra', lastVersion: 3 }),
    ];
    const versions = new Map([
      ['p1', [version(1)]],
      ['p2', [version(1), version(2), version(3, false)]],
    ]);

    expect(startableProcesses({ processes, versions })).toEqual([
      { definitionId: 'p1', version: 1, name: 'Atendimento' },
      { definitionId: 'p2', version: 2, name: 'Compra' },
    ]);
  });

  it('deixa de fora o processo sem versão ativa, o sem versão publicada e o arquivado', () => {
    const processes = [
      summary({ id: 'p1', lastVersion: null }),
      summary({ id: 'p2', lastVersion: 2, archived: true }),
      summary({ id: 'p3', lastVersion: 1 }),
      summary({ id: 'p4', lastVersion: 1 }),
      summary({ id: 'p5', lastVersion: 1 }),
    ];
    const versions = new Map([
      ['p2', [version(1), version(2)]],
      ['p3', [version(1)]],
      ['p4', [version(1, false)]],
    ]);

    expect(
      startableProcesses({ processes, versions }).map(
        (item) => item.definitionId,
      ),
    ).toEqual(['p3']);
  });
});

describe('processWithLaterVersion', () => {
  const run = { definitionId: 'p1', version: 1 };

  it('devolve o processo cuja última versão é maior que a da execução', () => {
    const process = summary({ id: 'p1', lastVersion: 3 });

    expect(processWithLaterVersion({ processes: [process], run })).toBe(
      process,
    );
  });

  it('não devolve o processo quando a execução já está na última versão', () => {
    const processes = [summary({ id: 'p1', lastVersion: 1 })];

    expect(processWithLaterVersion({ processes, run })).toBeUndefined();
  });

  it('não devolve o processo que saiu da lista, foi arquivado ou perdeu as versões', () => {
    expect(processWithLaterVersion({ processes: [], run })).toBeUndefined();
    expect(
      processWithLaterVersion({
        processes: [summary({ id: 'p1', lastVersion: 3, archived: true })],
        run,
      }),
    ).toBeUndefined();
    expect(
      processWithLaterVersion({
        processes: [summary({ id: 'p1', lastVersion: null })],
        run,
      }),
    ).toBeUndefined();
  });
});

describe('newerVersion', () => {
  const run = { version: 1 };

  it('devolve a última versão ativa quando é mais nova que a da execução', () => {
    const versions = [version(1), version(2), version(3)];

    expect(newerVersion({ versions, run })).toBe(3);
  });

  it('não anuncia a versão mais nova que foi desativada, e sim a ativa anterior', () => {
    const versions = [version(1), version(2), version(3, false)];

    expect(newerVersion({ versions, run })).toBe(2);
  });

  it('não avisa quando as mais novas estão desativadas ou a execução está na última ativa', () => {
    expect(
      newerVersion({ versions: [version(1), version(2, false)], run }),
    ).toBeUndefined();
    expect(newerVersion({ versions: [version(1)], run })).toBeUndefined();
    expect(newerVersion({ versions: [], run })).toBeUndefined();
  });
});
