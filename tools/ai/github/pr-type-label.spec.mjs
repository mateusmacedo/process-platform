import { describe, expect, it, vi } from 'vitest';

import { main } from './pr-type-label.mjs';

function fakeDeps(pr) {
  const output = { log: [], error: [] };
  const gh = vi.fn((args) => (args[0] === 'pr' ? JSON.stringify(pr) : ''));
  return {
    output,
    gh,
    deps: {
      github: { gh },
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

describe('pr-type-label', () => {
  it('põe a label de tipo do prefixo da branch quando o PR não tem nenhuma', () => {
    const { deps, gh, output } = fakeDeps({
      labels: [{ name: 'area:board' }],
      headRefName: 'fix/GH-9-card-move',
    });
    expect(main(['--pr', '30'], deps)).toBe(0);
    expect(gh).toHaveBeenLastCalledWith(
      [
        'api',
        '--method',
        'POST',
        'repos/mateusmacedo/process-platform/issues/30/labels',
        '--input',
        '-',
      ],
      { input: '{"labels":["Bug"]}' },
    );
    expect(output.log[0]).toContain('label de tipo Bug');
  });

  it('mantém a label de tipo que o PR já tem', () => {
    const { deps, gh, output } = fakeDeps({
      labels: [{ name: 'Tooling' }],
      headRefName: 'chore/GH-21-x',
    });
    expect(main(['--pr', '22'], deps)).toBe(0);
    expect(gh).toHaveBeenCalledTimes(1);
    expect(output.log[0]).toContain('já tem a label de tipo Tooling');
  });

  it('não escolhe label para branch sem prefixo de tipo', () => {
    const { deps, gh, output } = fakeDeps({ labels: [], headRefName: 'wip' });
    expect(main(['--pr', '22'], deps)).toBe(0);
    expect(gh).toHaveBeenCalledTimes(1);
    expect(output.log[0]).toContain('não tem prefixo de tipo');
  });

  it('exige o número do PR', () => {
    const { deps } = fakeDeps({ labels: [], headRefName: 'wip' });
    expect(main(['--pr'], deps)).toBe(2);
  });
});
