import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';
import {
  isValidSelection,
  publishedProcesses,
  targetVersionsOf,
} from './migration-choice';

function version(number: number, active: boolean): VersionSummary {
  return {
    number,
    hash: `h${number}`,
    sourceRevision: `r${number}`,
    author: 'Ana',
    at: '2026-12-01T10:00:00Z',
    active,
  } as VersionSummary;
}

function process(id: string, lastVersion: number | null): ProcessSummary {
  return { id, name: id, lastVersion, archived: false } as ProcessSummary;
}

describe('publishedProcesses', () => {
  it('deixa de fora os processos que ainda não têm versão publicada', () => {
    const result = publishedProcesses([process('a', 1), process('b', null)]);
    expect(result.map((item) => item.id)).toEqual(['a']);
  });
});

describe('targetVersionsOf', () => {
  it('oferece só versões ativas e diferentes da origem, da mais antiga para a mais nova', () => {
    const versions = [
      version(3, true),
      version(1, true),
      version(2, false),
      version(4, true),
    ];
    const targets = targetVersionsOf(versions, 1);
    expect(targets.map((item) => item.number)).toEqual([3, 4]);
  });

  it('não oferece nada quando a única versão ativa é a da origem', () => {
    expect(targetVersionsOf([version(1, true)], 1)).toEqual([]);
  });
});

describe('isValidSelection', () => {
  it('exige processo, origem e destino diferentes entre si', () => {
    expect(
      isValidSelection({ processId: 'p-1', fromVersion: 1, toVersion: 2 }),
    ).toBe(true);
    expect(
      isValidSelection({ processId: 'p-1', fromVersion: 2, toVersion: 2 }),
    ).toBe(false);
    expect(
      isValidSelection({ processId: '', fromVersion: 1, toVersion: 2 }),
    ).toBe(false);
    expect(isValidSelection({ processId: 'p-1', fromVersion: 1 })).toBe(false);
  });
});
