import { useEffect, useRef, useState } from 'react';
import type { ApiResult } from '@/shared/api/api-result';
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import type {
  SimulationAnswer,
  SimulationBody,
  SimulationInput,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';

/** Pede ao serviço a simulação do desenho em edição; o editor não sabe de rota, espaço nem processo. */
export type ProcessSimulator = (
  body: SimulationBody,
) => Promise<ApiResult<SimulationResult>>;

const REFUSAL_FALLBACK = 'A simulação não aceitou essa ação.';

export interface UseSimulationParams {
  readonly simulator: ProcessSimulator;
  readonly document: ProcessDocumentPayload;
  readonly input: SimulationInput;
}

export interface SimulationState {
  /** O que a simulação respondeu por último; `null` até a primeira resposta. */
  readonly result: SimulationResult | null;
  /** Há um pedido a caminho; as ações esperam. */
  readonly busy: boolean;
  /** Por que o serviço recusou a última ação, que não entrou na simulação. */
  readonly refusal: string | null;
  /** Por que o pedido não voltou (rede ou serviço); `retry` o repete. */
  readonly failure: string | null;
  readonly act: (answer: SimulationAnswer) => void;
  /** Várias respostas num pedido só; o serviço as aplica em ordem e para na primeira que recusar. */
  readonly deliver: (answers: readonly SimulationAnswer[]) => void;
  /** Zera as respostas e começa do Início. */
  readonly restart: () => void;
  readonly retry: () => void;
}

interface Reading {
  /** As respostas que o serviço aceitou, em ordem. */
  readonly answers: readonly SimulationAnswer[];
  readonly result: SimulationResult | null;
  readonly refusal: string | null;
  readonly failure: string | null;
  readonly busy: boolean;
}

/** O pedido: as respostas a enviar e um contador, para repetir o mesmo pedido sem mudar as respostas. */
interface Attempt {
  readonly answers: readonly SimulationAnswer[];
  readonly count: number;
}

const LOADING: Reading = {
  answers: [],
  result: null,
  refusal: null,
  failure: null,
  busy: true,
};

interface SettleParams {
  readonly before: Reading;
  readonly sent: readonly SimulationAnswer[];
  readonly outcome: ApiResult<SimulationResult>;
}

function refusalOf(result: SimulationResult): string {
  const refused = result.issues.find((issue) => issue.answer !== null);
  return refused?.message ?? REFUSAL_FALLBACK;
}

/**
 * Aplica a resposta ao que a tela sabe. Uma resposta recusada para o serviço devolve o estado de antes dela e `applied`
 * menor que o enviado: a tela fica com as respostas que entraram e mostra o motivo.
 */
function settle({ before, sent, outcome }: SettleParams): Reading {
  if (!outcome.ok) {
    return {
      ...before,
      busy: false,
      refusal: null,
      failure: processErrorMessage(outcome.error),
    };
  }
  const result = outcome.value;
  if (result.applied >= sent.length) {
    return {
      answers: sent,
      result,
      refusal: null,
      failure: null,
      busy: false,
    };
  }
  return {
    answers: sent.slice(0, result.applied),
    result,
    refusal: refusalOf(result),
    failure: null,
    busy: false,
  };
}

/**
 * A simulação etapa a etapa: o serviço não guarda estado, então cada ação vira um pedido novo com o desenho, os dados
 * de exemplo e todas as respostas aceitas até ali. Resposta que chega depois de outro pedido é descartada.
 * NOTE: o simulador, o desenho e os dados de exemplo são lidos de uma referência; só um pedido novo envia de novo.
 */
export function useSimulation(params: UseSimulationParams): SimulationState {
  const [attempt, setAttempt] = useState<Attempt>({ answers: [], count: 0 });
  const [reading, setReading] = useState<Reading>(LOADING);
  const latest = useRef(params);

  useEffect(() => {
    latest.current = params;
  });

  useEffect(() => {
    const { simulator, document, input } = latest.current;
    const sent = attempt.answers;
    let current = true;
    setReading((before) => ({ ...before, busy: true, failure: null }));
    void simulator({ document, input, answers: sent }).then((outcome) => {
      if (current) {
        setReading((before) => settle({ before, sent, outcome }));
      }
    });
    return () => {
      current = false;
    };
  }, [attempt]);

  function deliver(answers: readonly SimulationAnswer[]) {
    if (reading.busy) {
      return;
    }
    setAttempt(({ count }) => ({
      answers: [...reading.answers, ...answers],
      count: count + 1,
    }));
  }

  function act(answer: SimulationAnswer) {
    deliver([answer]);
  }

  function restart() {
    setReading(LOADING);
    setAttempt(({ count }) => ({ answers: [], count: count + 1 }));
  }

  function retry() {
    setAttempt(({ answers, count }) => ({ answers, count: count + 1 }));
  }

  const { result, busy, refusal, failure } = reading;
  return { result, busy, refusal, failure, act, deliver, restart, retry };
}
