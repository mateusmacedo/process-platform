'use client';

import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import type { ProcessCatalogAccess } from '@/shared/process/use-process-catalog';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import type { ProcessVersions } from '../use-process-versions';
import {
  isValidSelection,
  type MigrationSelection,
  publishedProcesses,
  sortedByNumber,
  targetVersionsOf,
} from './migration-choice';
import { MigrationVersionPickers } from './migration-version-pickers';

export interface MigrationChoiceStepProps {
  readonly catalog: ProcessCatalogAccess;
  readonly processId: string;
  readonly versions: ProcessVersions;
  readonly onPickProcess: (processId: string) => void;
  readonly onContinue: (selection: MigrationSelection) => void;
}

/** Escolhe o processo e as versões de origem e de destino; a comparação vem depois. */
export function MigrationChoiceStep(props: Readonly<MigrationChoiceStepProps>) {
  const { catalog, processId, onPickProcess, onContinue } = props;
  const selectId = useId();
  const [fromVersion, setFromVersion] = useState<number | null>(null);
  const [toVersion, setToVersion] = useState<number | null>(null);

  useScreenReady(!catalog.loaded);

  if (catalog.unavailable === 'no-workspace') {
    return (
      <EmptyState message="Escolha um espaço de trabalho para migrar execuções." />
    );
  }
  if (catalog.loadFailure !== null) {
    return (
      <ErrorState
        message={catalog.loadFailure.message}
        onRetry={() => void catalog.reload()}
      />
    );
  }
  if (!catalog.loaded) {
    return <LoadingState label="Carregando os processos" />;
  }
  const processes = publishedProcesses(catalog.processes);
  if (processes.length === 0) {
    return <EmptyState message="Nenhum processo publicado" />;
  }

  const selection: Partial<MigrationSelection> = {
    processId,
    fromVersion: fromVersion ?? undefined,
    toVersion: toVersion ?? undefined,
  };
  const canContinue = isValidSelection(selection);

  return (
    <div className="d-grid gap-3">
      <div>
        <label htmlFor={`${selectId}-process`} className="form-label">
          Processo
        </label>
        <CFormSelect
          id={`${selectId}-process`}
          value={processId}
          onChange={(event) => {
            setFromVersion(null);
            setToVersion(null);
            onPickProcess(event.target.value);
          }}
        >
          <option value="">Escolha um processo</option>
          {processes.map((process) => (
            <option key={process.id} value={process.id}>
              {process.name}
            </option>
          ))}
        </CFormSelect>
      </div>
      {processId === '' ? null : (
        <VersionsArea
          versions={props.versions}
          fromVersion={fromVersion}
          toVersion={toVersion}
          onFrom={setFromVersion}
          onTo={setToVersion}
        />
      )}
      <div>
        <CButton
          color="primary"
          disabled={!canContinue}
          type="button"
          onClick={() => {
            if (isValidSelection(selection)) {
              onContinue(selection);
            }
          }}
        >
          Continuar
        </CButton>
      </div>
    </div>
  );
}

interface VersionsAreaProps {
  readonly versions: ProcessVersions;
  readonly fromVersion: number | null;
  readonly toVersion: number | null;
  readonly onFrom: (version: number) => void;
  readonly onTo: (version: number) => void;
}

function VersionsArea(props: Readonly<VersionsAreaProps>) {
  const { versions, fromVersion, toVersion, onFrom, onTo } = props;
  const { reading } = versions;
  if (reading.kind === 'loading') {
    return <LoadingState label="Carregando as versões" />;
  }
  if (reading.kind === 'failed') {
    return <ErrorState message={reading.message} onRetry={versions.retry} />;
  }
  const origins = sortedByNumber(reading.versions);
  const targets = targetVersionsOf(reading.versions, fromVersion);
  if (origins.length === 0) {
    return <EmptyState message="Nenhuma versão publicada deste processo." />;
  }
  return (
    <MigrationVersionPickers
      origins={origins}
      targets={targets}
      fromVersion={fromVersion}
      toVersion={toVersion}
      onFrom={onFrom}
      onTo={onTo}
    />
  );
}
