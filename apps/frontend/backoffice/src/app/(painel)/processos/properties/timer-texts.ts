import type { StartTimerKind } from '../model/start-timer';
import type { TimerKind } from '../model/timer-definition';

export interface KindTexts {
  /** O começo de "Dispara após 2 dias.", com o tempo por extenso. */
  readonly lead: string;
  /** Quando a contagem começa, para quem usa os campos. */
  readonly fieldsHelp: string;
  readonly expressionHelp: string;
  readonly expressionExample: string;
}

/** O que o editor de tempo diz, conforme o lugar do evento. */
export interface TimerTexts {
  readonly choice: string;
  readonly missing: string;
  readonly kinds: Readonly<Record<TimerKind, KindTexts>>;
}

const EXPRESSION_EXAMPLES: Readonly<Record<TimerKind, string>> = {
  duration: '"P" + string(int(etapas.pedido.prazo)) + "D"',
  date: 'etapas.pedido.vencimento + "T09:00:00-03:00"',
  cycle: '"R/PT" + string(int(etapas.pedido.horas)) + "H"',
};

const EXPRESSION_RESULTS: Readonly<Record<TimerKind, string>> = {
  duration:
    'uma duração em ISO 8601, como P2D para 2 dias ou PT4H para 4 horas.',
  date: 'uma data com horário em ISO 8601, como 2027-01-31T18:00:00-03:00.',
  cycle: 'uma repetição em ISO 8601, como R3/P1D para a cada 1 dia, 3 vezes.',
};

interface KindTextsParams {
  readonly kind: TimerKind;
  readonly lead: string;
  readonly fieldsHelp: string;
  /** O que a expressão pode ler, em "Com os dados do que veio antes, a expressão dá…". */
  readonly source: string;
}

function kindTexts(params: KindTextsParams): KindTexts {
  const { kind, lead, fieldsHelp, source } = params;
  return {
    lead,
    fieldsHelp,
    expressionHelp: `Com os dados ${source}, a expressão dá ${EXPRESSION_RESULTS[kind]}`,
    expressionExample: EXPRESSION_EXAMPLES[kind],
  };
}

const BEFORE_ACTIVITY = 'do que veio antes da atividade';

const BEFORE_BLOCK = 'das etapas anteriores';

/** O tempo do Início não tem duração: antes de o processo começar, não há de onde contá-la. */
export type StartTimerTexts = Omit<TimerTexts, 'kinds'> & {
  readonly kinds: Readonly<Record<StartTimerKind, KindTexts>>;
};

const START_EXPRESSIONS: Readonly<Record<StartTimerKind, KindTexts>> = {
  date: {
    lead: 'Começa',
    fieldsHelp:
      'O processo começa uma vez. Se a data já passou quando o vínculo é ativado, ele começa logo.',
    expressionHelp: `A expressão é calculada quando o vínculo é ativado e dá ${EXPRESSION_RESULTS.date}`,
    expressionExample: '"2027-01-31T18:00"',
  },
  cycle: {
    lead: 'Começa',
    fieldsHelp:
      'Cada vez começa uma execução nova. As vezes que já passaram quando o vínculo é ativado não contam.',
    expressionHelp: `A expressão é calculada quando o vínculo é ativado e dá ${EXPRESSION_RESULTS.cycle}`,
    expressionExample: '"R/2027-01-31T09:00/P1D"',
  },
};

/** O tempo do Início começa o processo, contado da ativação do vínculo por evento. */
export const START_TIMER_TEXTS: StartTimerTexts = {
  choice: 'Quando começa',
  missing: 'Escolha quando o processo começa.',
  kinds: START_EXPRESSIONS,
};

/** O tempo da borda conta desde o começo da atividade. */
export const BOUNDARY_TIMER_TEXTS: TimerTexts = {
  choice: 'Quando dispara',
  missing: 'Escolha quando o evento dispara.',
  kinds: {
    duration: kindTexts({
      kind: 'duration',
      lead: 'Dispara',
      fieldsHelp: 'A contagem começa quando a atividade começa.',
      source: BEFORE_ACTIVITY,
    }),
    date: kindTexts({
      kind: 'date',
      lead: 'Dispara',
      fieldsHelp:
        'O horário é o deste navegador. Se a data já passou quando a atividade começa, o evento dispara na hora.',
      source: BEFORE_ACTIVITY,
    }),
    cycle: kindTexts({
      kind: 'cycle',
      lead: 'Dispara',
      fieldsHelp:
        'A primeira vez vem um intervalo depois do começo da atividade.',
      source: BEFORE_ACTIVITY,
    }),
  },
};

/** O tempo no meio do fluxo conta desde a chegada ao bloco, e a repetição vence uma vez só. */
export const FLOW_TIMER_TEXTS: TimerTexts = {
  choice: 'Até quando esperar',
  missing: 'Escolha até quando a execução espera.',
  kinds: {
    duration: kindTexts({
      kind: 'duration',
      lead: 'Segue',
      fieldsHelp: 'A contagem começa quando a execução chega a este bloco.',
      source: BEFORE_BLOCK,
    }),
    date: kindTexts({
      kind: 'date',
      lead: 'Segue',
      fieldsHelp:
        'O horário é o deste navegador. Se a data já passou quando a execução chega aqui, ela segue na hora.',
      source: BEFORE_BLOCK,
    }),
    cycle: kindTexts({
      kind: 'cycle',
      lead: 'Segue na próxima vez:',
      fieldsHelp:
        'No meio do fluxo a espera vence uma vez só: a execução segue na próxima vez da repetição.',
      source: BEFORE_BLOCK,
    }),
  },
};
