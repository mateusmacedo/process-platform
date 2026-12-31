'use client';

import { useRef, useState } from 'react';

import { ACCESS_UNAVAILABLE } from '@/shared/api/access-failures';
import type { ApiError } from '@/shared/api/api-result';
import type { PathExplanation as Explanation } from '@/shared/api/explanation-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useAssistanceEnabled } from '@/shared/hooks/use-assistance-enabled';
import { ErrorState } from '@/shared/ui/states';

import type { BoardLane } from '../model/board';
import { ExplanationResult } from './path-explanation-result';

export interface PathExplanationProps {
  readonly workspaceId: string;
  readonly cardId: string;
  /** Sem ela, o serviço explica a execução atual do cartão. */
  readonly runId?: string;
  /** As colunas do quadro, que dão o nome da coluna do cartão. */
  readonly lanes?: readonly BoardLane[];
}

type Phase =
  | { readonly kind: 'idle' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready'; readonly explanation: Explanation }
  | {
      readonly kind: 'failed';
      readonly error: ApiError;
      readonly runId?: string;
    };

const ANNOUNCEMENTS: Readonly<Record<Phase['kind'], string>> = {
  idle: '',
  loading: 'Montando a explicação do caminho…',
  ready: 'Explicação pronta.',
  failed: '',
};

interface Refusal {
  readonly message: string;
  readonly retry: boolean;
}

function refusalOf({ status, problem, message }: ApiError): Refusal {
  if (status === 403) {
    return { message, retry: false };
  }
  if (problem?.type === ACCESS_UNAVAILABLE) {
    return { message, retry: true };
  }
  if (problem?.type === 'assistance_disabled') {
    return {
      message: 'A operação assistida foi desligada neste espaço.',
      retry: false,
    };
  }
  if (status === 503) {
    return {
      message: 'A explicação do caminho está indisponível agora.',
      retry: true,
    };
  }
  return { message: 'Não foi possível explicar o caminho.', retry: true };
}

interface FailureProps {
  readonly error: ApiError;
  readonly onRetry: () => void;
}

function Failure({ error, onRetry }: Readonly<FailureProps>) {
  const { message, retry } = refusalOf(error);
  if (retry) {
    const detail = error.message === message ? '' : error.message;
    return <ErrorState message={message} detail={detail} onRetry={onRetry} />;
  }
  return (
    <div className="alert alert-warning small mb-0" role="alert">
      {message}
    </div>
  );
}

function ExplainCardPath({
  workspaceId,
  cardId,
  runId,
  lanes,
}: Readonly<PathExplanationProps>) {
  const api = usePanelApi().explanations;
  const [phase, setPhase] = useState<Phase>({ kind: 'idle' });
  const latest = useRef(0);

  async function ask(target: string | undefined) {
    latest.current += 1;
    const request = latest.current;
    setPhase({ kind: 'loading' });
    const result = await api.explain({ workspaceId, cardId, runId: target });
    if (request !== latest.current) {
      return;
    }
    setPhase(
      result.ok
        ? { kind: 'ready', explanation: result.value }
        : { kind: 'failed', error: result.error, runId: target },
    );
  }

  const loading = phase.kind === 'loading';
  return (
    <div className="d-grid gap-2">
      <div>
        <button
          type="button"
          className="btn btn-sm btn-outline-secondary"
          aria-disabled={loading}
          onClick={() => {
            if (!loading) {
              void ask(runId);
            }
          }}
        >
          Explicar caminho
        </button>
      </div>
      <output className="d-block small text-body-secondary">
        {ANNOUNCEMENTS[phase.kind]}
      </output>
      {phase.kind === 'failed' ? (
        <Failure error={phase.error} onRetry={() => void ask(phase.runId)} />
      ) : null}
      {phase.kind === 'ready' ? (
        <ExplanationResult
          explanation={phase.explanation}
          lanes={lanes}
          onExplainRun={(target) => void ask(target)}
        />
      ) : null}
    </div>
  );
}

/** O botão "Explicar caminho" do cartão: só existe com a operação assistida ligada e só lê quando a pessoa pede. */
export function PathExplanation(props: Readonly<PathExplanationProps>) {
  const enabled = useAssistanceEnabled({
    workspaceId: props.workspaceId,
    wanted: true,
  });
  return enabled ? <ExplainCardPath {...props} /> : null;
}
