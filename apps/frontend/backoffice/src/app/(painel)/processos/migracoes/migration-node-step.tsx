'use client';

import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationPlan } from '@/shared/api/migration-contract';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import type { ProcessSource } from '../use-process-versions';
import { AnalysisStep } from './analysis-step';
import type { MigrationSelection } from './migration-choice';
import { MigrationNodeMap } from './migration-node-map';
import type { CardTitleReader } from './use-card-titles';
import { usePlanCreation } from './use-plan-creation';
import { useVersionNodes, type VersionNodes } from './use-version-nodes';

export interface MigrationNodeStepProps {
  readonly api: MigrationApi;
  readonly source: ProcessSource | null;
  readonly workspaceId: string;
  readonly selection: MigrationSelection;
  readonly plan: MigrationPlan | null;
  readonly readCard: CardTitleReader;
  readonly onPlan: (plan: MigrationPlan) => void;
}

/** Cria o plano da escolha, deixa o mapa de nós editável e, com o plano pronto, mostra a análise. */
export function MigrationNodeStep(props: Readonly<MigrationNodeStepProps>) {
  const { api, source, workspaceId, selection, plan, readCard, onPlan } = props;
  const creation = usePlanCreation({
    api,
    workspaceId,
    selection,
    plan,
    onPlan,
  });
  const nodes = useVersionNodes({
    source,
    processId: selection.processId,
    fromVersion: selection.fromVersion,
    toVersion: selection.toVersion,
  });

  if (plan === null) {
    if (creation.creation.kind === 'failed') {
      return (
        <ErrorState
          message={creation.creation.message}
          onRetry={creation.retry}
        />
      );
    }
    return <LoadingState label="Criando o plano de migração" />;
  }

  const stepNodes = nodes.reading.kind === 'ready' ? nodes.reading.origin : [];
  return (
    <div className="d-grid gap-4">
      <NodeMapArea
        api={api}
        nodes={nodes}
        workspaceId={workspaceId}
        plan={plan}
        onPlan={onPlan}
      />
      <AnalysisStep
        workspaceId={workspaceId}
        plan={plan}
        api={api}
        stepNodes={stepNodes}
        readCard={readCard}
      />
    </div>
  );
}

interface NodeMapAreaProps {
  readonly api: MigrationApi;
  readonly nodes: VersionNodes;
  readonly workspaceId: string;
  readonly plan: MigrationPlan;
  readonly onPlan: (plan: MigrationPlan) => void;
}

function NodeMapArea(props: Readonly<NodeMapAreaProps>) {
  const { api, nodes, workspaceId, plan, onPlan } = props;
  const { reading } = nodes;
  if (reading.kind === 'loading') {
    return <LoadingState label="Carregando os nós das versões" />;
  }
  if (reading.kind === 'failed') {
    return <ErrorState message={reading.message} onRetry={nodes.retry} />;
  }
  return (
    <MigrationNodeMap
      api={api}
      workspaceId={workspaceId}
      plan={plan}
      origin={reading.origin}
      target={reading.target}
      onPlanChange={onPlan}
    />
  );
}
