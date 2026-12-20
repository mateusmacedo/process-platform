import { fireEvent, render, screen } from '@testing-library/react';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { VersionSummary } from '@/shared/api/process-contract';
import type { ProcessVersions } from '../use-process-versions';
import { MigrationCompareStep } from './migration-compare-step';

function versionsWith(reading: ProcessVersions['reading']): ProcessVersions {
  return {
    reading,
    retry: vi.fn(),
    deactivate: vi.fn(async () => null),
  };
}

function summary(number: number): VersionSummary {
  return {
    number,
    hash: `h${number}`,
    sourceRevision: `r${number}`,
    author: 'Ana',
    at: '2026-12-01T10:00:00Z',
    active: true,
  };
}

function renderStep(versions: ProcessVersions) {
  const onBack = vi.fn();
  const onContinue = vi.fn();
  render(
    <MigrationCompareStep
      source={{ api: fakeProcessApi([]), workspaceId: 'w-1' }}
      processId="p-1"
      versions={versions}
      onBack={onBack}
      onContinue={onContinue}
    />,
  );
  return { onBack, onContinue };
}

describe('MigrationCompareStep', () => {
  it('mostra o carregamento enquanto as versões chegam', () => {
    renderStep(versionsWith({ kind: 'loading' }));
    expect(screen.getByText('Carregando as versões')).toBeTruthy();
  });

  it('mostra a falha das versões e tenta de novo', () => {
    const versions = versionsWith({ kind: 'failed', message: 'Sem conexão.' });
    renderStep(versions);
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(versions.retry).toHaveBeenCalled();
  });

  it('oferece a comparação e as ações de voltar e continuar quando as versões chegaram', () => {
    const { onBack, onContinue } = renderStep(
      versionsWith({ kind: 'ready', versions: [summary(1), summary(2)] }),
    );
    expect(
      screen.getByRole('button', { name: 'Comparar revisões' }),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Voltar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    expect(onBack).toHaveBeenCalled();
    expect(onContinue).toHaveBeenCalled();
  });
});
