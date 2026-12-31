'use client';

import {
  createContext,
  type ReactNode,
  useContext,
  useMemo,
  useRef,
  useState,
} from 'react';

import type { ProposedExample } from '@/shared/api/assistance-contract';
import { MAX_DURATION_MS, reportMeasure } from '@/shared/api/client-events';
import type { ProcessDocument } from '../model/document';
import type { DocumentValidator } from '../use-document-validation';
import type { ProcessSimulator } from '../use-simulation';
import type {
  CaseOutcome,
  ExpectedResult,
  MeasuredAt,
} from './model/expectation';

export type MeasureOrigin = 'assisted' | 'manual';
export type Boundary = 'matched' | 'diverged';

/** A proposta a comparar com o desenho de agora, antes de aplicar. */
export interface ProposalUnderTest {
  readonly document: ProcessDocument;
  readonly decisionId: string;
  readonly examples?: readonly ProposedExample[];
}

export interface CaseRun {
  readonly before?: CaseOutcome;
  readonly after?: CaseOutcome;
}

export interface ExpectationRun extends MeasuredAt {
  /** A rodada compara o desenho com uma proposta. */
  readonly preview: boolean;
  readonly decisionRef: string;
  readonly cases: Readonly<Record<string, CaseRun>>;
}

interface Verification {
  readonly origin: MeasureOrigin;
  readonly startedAt: number;
  readonly sent: Set<Boundary>;
}

export interface ExpectationMemory {
  /** O esperado de cada caso, por `decisão/caso`. */
  readonly expected: Readonly<Record<string, ExpectedResult>>;
  readonly expect: (key: string, result: ExpectedResult | null) => void;
  readonly run: ExpectationRun | null;
  readonly updateRun: (
    update: (run: ExpectationRun | null) => ExpectationRun | null,
  ) => void;
  /** Começa o relógio de novo; sem `restart`, só se ainda não houver um. */
  readonly begin: (origin: MeasureOrigin, restart?: boolean) => void;
  /** Conta o resultado no limite, uma vez de cada tipo por começo. */
  readonly measure: (boundary: Boundary) => void;
}

/** O que a tabela de expectativas guarda enquanto o editor está aberto. */
export function useExpectationMemory(): ExpectationMemory {
  const [expected, setExpected] = useState<Record<string, ExpectedResult>>({});
  const [run, setRun] = useState<ExpectationRun | null>(null);
  const verification = useRef<Verification | null>(null);
  const actions = useMemo(
    () => ({
      expect: (key: string, result: ExpectedResult | null) =>
        setExpected((current) => {
          const { [key]: _previous, ...rest } = current;
          return result === null ? rest : { ...rest, [key]: result };
        }),
      begin: (origin: MeasureOrigin, restart = false) => {
        if (restart || verification.current === null) {
          const startedAt = performance.now();
          verification.current = { origin, startedAt, sent: new Set() };
        }
      },
      measure: (boundary: Boundary) => {
        const started = verification.current;
        if (started === null || started.sent.has(boundary)) {
          return;
        }
        started.sent.add(boundary);
        const elapsed = Math.round(performance.now() - started.startedAt);
        const durationMs = Math.min(elapsed, MAX_DURATION_MS);
        reportMeasure(window.location.pathname, (route) => ({
          kind: 'simulation_verified',
          route,
          durationMs,
          boundary,
          origin: started.origin,
        }));
      },
    }),
    [],
  );
  return useMemo(
    () => ({ expected, run, updateRun: setRun, ...actions }),
    [expected, run, actions],
  );
}

/** O que a simulação precisa do editor para a tabela de expectativas. */
export interface ExpectationsScope {
  readonly memory: ExpectationMemory;
  readonly editorChange: number;
  readonly levelPath: readonly string[];
  readonly simulator?: ProcessSimulator;
  readonly validator?: DocumentValidator;
  readonly replaceDocument?: (next: ProcessDocument) => void;
}

const ScopeContext = createContext<ExpectationsScope | null>(null);

export interface ExpectationsProviderProps
  extends Omit<ExpectationsScope, 'memory'> {
  readonly children: ReactNode;
}

export function ExpectationsProvider({
  children,
  editorChange,
  levelPath,
  simulator,
  validator,
  replaceDocument,
}: Readonly<ExpectationsProviderProps>) {
  const memory = useExpectationMemory();
  const scope = useMemo(
    () => ({
      memory,
      editorChange,
      levelPath,
      simulator,
      validator,
      replaceDocument,
    }),
    [memory, editorChange, levelPath, simulator, validator, replaceDocument],
  );
  return (
    <ScopeContext.Provider value={scope}>{children}</ScopeContext.Provider>
  );
}

/** `null` fora do editor, quando a simulação é aberta sozinha. */
export function useExpectationsScope(): ExpectationsScope | null {
  return useContext(ScopeContext);
}
