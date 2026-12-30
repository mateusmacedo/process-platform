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
import type { SimulationStart } from '@/shared/api/process-simulation-start-contract';
import type { SampleContent } from '@/shared/api/sample-set-contract';

/** Pede ao serviço a simulação do desenho em edição; o editor não sabe de rota, espaço nem processo. */
export type ProcessSimulator = (
  body: SimulationBody,
) => Promise<ApiResult<SimulationResult>>;

const REFUSAL_FALLBACK = 'A simulação não aceitou essa ação.';

export interface UseSimulationParams {
  readonly simulator: ProcessSimulator;
  readonly document: ProcessDocumentPayload;
  readonly input: SimulationInput;
  /** A pessoa escolhe por onde começar: nenhum pedido sai antes de `begin`. */
  readonly choosesStart?: boolean;
}

export interface SimulationState {
  /** Falta escolher por onde começar. */
  readonly choosing: boolean;
  /** Começa pelo Início escolhido. */
  readonly begin: (start: SimulationStart) => void;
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
  /** Zera as respostas e começa do Início, ou volta à escolha dele. */
  readonly restart: () => void;
  /** Começa de novo com o conteúdo de um conjunto de exemplo: o Início, os dados e as respostas dele. */
  readonly replay: (content: SampleContent) => void;
  /** Quantas vezes a simulação recomeçou; o que veio de antes já não descreve as respostas. */
  readonly round: number;
  /** O que a simulação tem agora, para guardar como conjunto de exemplo. */
  readonly content: SampleContent;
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
  /** Falso enquanto a pessoa não escolhe por onde começar. */
  readonly begun: boolean;
  readonly start?: SimulationStart;
  /** Os dados do conjunto carregado; sem eles, os de quem abriu a simulação. */
  readonly input?: SimulationInput;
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
  const { choosesStart = false } = params;
  const [attempt, setAttempt] = useState<Attempt>({
    begun: !choosesStart,
    answers: [],
    count: 0,
  });
  const [reading, setReading] = useState<Reading>(LOADING);
  const [round, setRound] = useState(0);
  const latest = useRef(params);

  useEffect(() => {
    latest.current = params;
  });

  useEffect(() => {
    if (!attempt.begun) {
      return;
    }
    const { simulator, document, input } = latest.current;
    const { start, answers: sent } = attempt;
    let current = true;
    setReading((before) => ({ ...before, busy: true, failure: null }));
    const body = { document, input: attempt.input ?? input, answers: sent };
    const request = start === undefined ? body : { ...body, start };
    void simulator(request).then((outcome) => {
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
    setAttempt((before) => ({
      ...before,
      answers: [...reading.answers, ...answers],
      count: before.count + 1,
    }));
  }

  function act(answer: SimulationAnswer) {
    deliver([answer]);
  }

  function begin(start: SimulationStart) {
    setReading(LOADING);
    setAttempt(({ count }) => ({
      begun: true,
      start,
      answers: [],
      count: count + 1,
    }));
  }

  function restart() {
    setRound((before) => before + 1);
    setReading(LOADING);
    setAttempt(({ count }) => ({
      begun: !choosesStart,
      answers: [],
      count: count + 1,
    }));
  }

  function replay(content: SampleContent) {
    setReading(LOADING);
    setAttempt(({ count }) => ({
      ...content,
      begun: true,
      count: count + 1,
    }));
  }

  function retry() {
    setAttempt((before) => ({ ...before, count: before.count + 1 }));
  }

  const { result, busy, refusal, failure } = reading;
  const choosing = !attempt.begun;
  return {
    choosing,
    begin,
    result,
    busy,
    refusal,
    failure,
    act,
    deliver,
    restart,
    replay,
    round,
    content: {
      ...(attempt.start === undefined ? {} : { start: attempt.start }),
      input: attempt.input ?? params.input,
      answers: reading.answers,
    },
    retry,
  };
}
