import { ReactFlowProvider } from '@xyflow/react';
import { useMemo } from 'react';
import type {
  OpenStep,
  SimulationAnswer,
  SimulationEffect,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import { CorrelationKeys } from './correlation-keys';
import type { KeyReading } from './model/correlation-view';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import { type AwaitedMessage, messageRecipients } from './simulation-delivery';
import { SimulationStep } from './simulation-step';
import { simulationStepDetails } from './simulation-step-details';
import { SimulationTrail } from './simulation-trail';
import { type DocumentStep, documentSteps } from './viewer/document-steps';
import { ProcessRunViewer } from './viewer/process-run-viewer';
import { UNNAMED_STEP } from './viewer/step-details';

function statusText(result: SimulationResult): string {
  if (result.status === 'completed') {
    return result.outcome
      ? `Fim do processo: ${result.outcome.label}.`
      : 'Fim do processo.';
  }
  return 'Simulação em andamento: aja nas etapas ao lado.';
}

interface ExpiryParams {
  readonly steps: readonly DocumentStep[];
  readonly step: string;
}

/** O prazo de atendimento da etapa vence pela saída "Prazo expirado" (a política ausente vale `expired-path`). */
function expiresByExit({ steps, step }: ExpiryParams): boolean {
  const policy = steps.find((item) => item.stepRef === step)?.onExpiry;
  return policy === undefined || policy === 'expired-path';
}

/** Os sinais que cada ficha escuta, pelo que a trilha abriu e ainda não fechou. */
function listenedSignals(
  trail: readonly SimulationEffect[],
): ReadonlyMap<string, readonly (string | null)[]> {
  const listening = new Map<string, (string | null)[]>();
  for (const effect of trail) {
    if (effect.type === 'subscription-opened') {
      const names = listening.get(effect.token) ?? [];
      listening.set(effect.token, [...names, effect.signalName]);
    } else if (effect.type === 'subscription-closed') {
      const names = listening.get(effect.token) ?? [];
      listening.set(
        effect.token,
        names.filter((name) => name !== effect.signalName),
      );
    }
  }
  return listening;
}

/** As mensagens que cada ficha espera, pelo que a trilha abriu e ainda não fechou. */
function awaitedMessages(
  trail: readonly SimulationEffect[],
): ReadonlyMap<string, readonly AwaitedMessage[]> {
  const waits = new Map<string, readonly AwaitedMessage[]>();
  for (const effect of trail) {
    if (effect.type === 'message-wait-opened') {
      const { exception, messageName } = effect;
      const open = waits.get(effect.token) ?? [];
      waits.set(effect.token, [...open, { exception, messageName }]);
    } else if (effect.type === 'message-wait-closed') {
      const open = waits.get(effect.token) ?? [];
      const kept = open.filter(
        (wait) =>
          wait.exception !== effect.exception ||
          wait.messageName !== effect.messageName,
      );
      waits.set(effect.token, kept);
    }
  }
  return waits;
}

interface AcceptsAnswerParams {
  readonly step: OpenStep;
  readonly listening: ReadonlyMap<string, readonly (string | null)[]>;
  readonly awaited: ReadonlyMap<string, readonly AwaitedMessage[]>;
}

/** O subprocesso aberto por dentro só aparece na lista enquanto um evento de borda dele pode disparar. */
function acceptsAnswer(params: AcceptsAnswerParams): boolean {
  const { step, listening, awaited } = params;
  if (step.state !== 'scope') {
    return true;
  }
  const triggers = [
    step.exceptions,
    step.boundaryTimers,
    listening.get(step.token) ?? [],
    awaited.get(step.token) ?? [],
  ];
  return triggers.some((list) => list.length > 0);
}

interface CorrelationReadingParams {
  readonly result: SimulationResult;
  readonly steps: readonly DocumentStep[];
}

/** NOTE: a chave de um processo chamado não está nas definições deste; o nome dela só vem na trilha. */
function correlationReadings({
  result,
  steps,
}: CorrelationReadingParams): readonly KeyReading[] {
  const names = new Map<string, string>();
  const calculated = new Set<string>();
  for (const effect of result.trail) {
    if (effect.type === 'correlation-updated') {
      names.set(effect.key, effect.keyName);
      if (effect.origin === 'context') {
        calculated.add(effect.key);
      }
    }
  }
  return result.correlations.map(({ key, step, values, failed }) => {
    const reading = {
      key,
      name: names.get(key),
      calculated: calculated.has(key),
      values,
      missing: failed,
    };
    if (step === null) {
      return reading;
    }
    const caller = steps.find((item) => item.stepRef === step);
    const name = caller?.label.trim() || UNNAMED_STEP;
    return { ...reading, calledBy: { stepRef: step, name } };
  });
}

export interface SimulationRunProps {
  /** O desenho em edição, no texto em que o editor o grava. */
  readonly documentText: string;
  readonly declarations?: Declarations;
  readonly result: SimulationResult;
  readonly busy: boolean;
  readonly onAct: (answer: SimulationAnswer) => void;
  /** Leva várias respostas juntas, para a mensagem que chega a mais de uma etapa; sem ela, vai só à etapa informada. */
  readonly onDeliver?: (answers: readonly SimulationAnswer[]) => void;
}

/**
 * Onde a simulação está: o diagrama com o caminho percorrido, o estado, as etapas abertas com as ações, os problemas
 * por etapa e a trilha.
 *
 * WHY: aberta no editor, a simulação ficaria no provedor do canvas dele; ao fechar, levaria os blocos junto.
 */
export function SimulationRun({
  documentText,
  declarations = EMPTY_DECLARATIONS,
  result,
  busy,
  onAct,
  onDeliver,
}: Readonly<SimulationRunProps>) {
  const steps = useMemo(() => documentSteps(documentText), [documentText]);
  const details = useMemo(
    () => simulationStepDetails({ steps, result }),
    [steps, result],
  );
  const listening = useMemo(
    () => listenedSignals(result.trail),
    [result.trail],
  );
  const awaited = useMemo(() => awaitedMessages(result.trail), [result.trail]);
  const open = result.open.filter((step) =>
    acceptsAnswer({ step, listening, awaited }),
  );
  const delivery = onDeliver && {
    recipientsOf: (messageName: string) =>
      messageRecipients({ messageName, result, awaited, declarations }),
    deliver: onDeliver,
  };
  const problems = result.issues.filter((issue) => issue.answer === null);
  return (
    <div className="process-simulation">
      <div className="process-simulation__diagram">
        <ReactFlowProvider>
          <ProcessRunViewer
            documentText={documentText}
            states={result.states}
            takenExits={result.takenExits}
            progress={result.progress}
            details={details}
          />
        </ReactFlowProvider>
      </div>
      <div className="process-simulation__steps d-grid gap-2 align-content-start">
        <output className="d-block small fw-semibold">
          {statusText(result)}
        </output>
        {open.length > 0 ? (
          <ul
            className="list-unstyled d-grid gap-2 mb-0"
            aria-label="Etapas ativas"
            aria-busy={busy}
          >
            {open.map((step) => (
              <SimulationStep
                key={step.token}
                open={step}
                busy={busy}
                onAct={onAct}
                expiresByExit={expiresByExit({ steps, step: step.step })}
                declarations={declarations}
                listened={listening.get(step.token)}
                awaited={awaited.get(step.token)}
                delivery={delivery}
              />
            ))}
          </ul>
        ) : null}
        {problems.length > 0 ? (
          <ul
            className="alert alert-warning small py-2 mb-0 ps-4"
            aria-label="Problemas da simulação"
          >
            {problems.map((problem) => (
              <li key={`${problem.code}:${problem.nodeId}:${problem.message}`}>
                {problem.message}
              </li>
            ))}
          </ul>
        ) : null}
        <CorrelationKeys
          declarations={declarations}
          readings={correlationReadings({ result, steps })}
          withoutValueNote="Na execução, só a mensagem endereçada à etapa chega."
        />
        <SimulationTrail trail={result.trail} declarations={declarations} />
      </div>
    </div>
  );
}
