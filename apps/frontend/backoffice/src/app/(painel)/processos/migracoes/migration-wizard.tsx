'use client';

import { CButton } from '@coreui/react';
import { useCallback, useState } from 'react';
import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationPlan } from '@/shared/api/migration-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';
import { useProcessVersions } from '../use-process-versions';
import type { MigrationSelection } from './migration-choice';
import { MigrationChoiceStep } from './migration-choice-step';
import { MigrationCompareStep } from './migration-compare-step';
import { MigrationNodeStep } from './migration-node-step';
import type { CardTitleReader } from './use-card-titles';

type WizardStep = 'choose' | 'compare' | 'nodes';

export interface MigrationWizardProps {
  /** A API de migrações; sem ela, a tela usa a do painel. */
  readonly migrationApi?: MigrationApi;
  /** A leitura do título de um cartão; sem ela, a tela usa a do painel. */
  readonly readCard?: CardTitleReader;
}

/** Conduz a migração de execuções: processo e versões, comparação, mapa de nós e análise. */
export function MigrationWizard(props: Readonly<MigrationWizardProps>) {
  const panelApi = usePanelApi();
  const api = props.migrationApi ?? panelApi.migrations;
  const readCard = props.readCard ?? panelApi.cards.viewCard;
  const catalog = useProcessCatalog();
  const [processId, setProcessId] = useState('');
  const [step, setStep] = useState<WizardStep>('choose');
  const [selection, setSelection] = useState<MigrationSelection | null>(null);
  const [plan, setPlan] = useState<MigrationPlan | null>(null);
  const versions = useProcessVersions({
    source: processId === '' ? null : catalog.source,
    processId,
  });
  const onPlan = useCallback((next: MigrationPlan) => setPlan(next), []);
  const source = catalog.source;
  const workspaceId = source?.workspaceId ?? '';

  if (selection === null || step === 'choose') {
    return (
      <MigrationChoiceStep
        catalog={catalog}
        processId={processId}
        versions={versions}
        onPickProcess={setProcessId}
        onContinue={(chosen) => {
          setPlan(null);
          setSelection(chosen);
          setStep('compare');
        }}
      />
    );
  }

  if (step === 'compare') {
    return (
      <MigrationCompareStep
        source={source}
        processId={selection.processId}
        versions={versions}
        onBack={() => setSelection(null)}
        onContinue={() => setStep('nodes')}
      />
    );
  }

  return (
    <div className="d-grid gap-3">
      <div>
        <CButton
          color="secondary"
          variant="outline"
          type="button"
          onClick={() => setStep('compare')}
        >
          Voltar à comparação
        </CButton>
      </div>
      <MigrationNodeStep
        api={api}
        source={source}
        workspaceId={workspaceId}
        selection={selection}
        plan={plan}
        readCard={readCard}
        onPlan={onPlan}
      />
    </div>
  );
}
