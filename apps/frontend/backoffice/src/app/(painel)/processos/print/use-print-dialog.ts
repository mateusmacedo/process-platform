import { useEffect, useEffectEvent, useMemo, useState } from 'react';

import type { StepStates } from '@/shared/process/step-marks';
import type { ProcessDocument } from '../model/document';
import type { ProcessPath } from '../model/subprocess';
import { levelKey } from '../viewer/run-arrangement';
import type { LevelMeasure } from './measure-level';
import { type PrintLevel, printLevels } from './print-levels';
import type { LevelChoice } from './print-options';
import { DEFAULT_FORMAT } from './print-paper';
import { MAX_SHEETS, type MeasuredLevel, printPlan } from './print-plan';

/** Quanto se espera o desenho ficar pronto, em milissegundos, antes de dizer que ele não ficou. */
export const DRAWING_TIMEOUT = 15_000;

const MAIN_PROCESS: ProcessPath = [];

/** Parada, com as folhas se desenhando no tamanho do papel ou com a janela de impressão do navegador aberta. */
type PrintPhase = 'idle' | 'preparing' | 'printing';

interface DeadlineParams {
  readonly active: boolean;
  readonly onExpire: () => void;
}

/** Conta o prazo enquanto há desenho a esperar; cada espera nova começa do zero. */
function useDeadline({ active, onExpire }: DeadlineParams): void {
  const expire = useEffectEvent(onExpire);
  useEffect(() => {
    if (!active) {
      return;
    }
    const timer = setTimeout(() => expire(), DRAWING_TIMEOUT);
    return () => clearTimeout(timer);
  }, [active]);
}

interface MeasuredLevelsParams {
  readonly levels: readonly PrintLevel[];
  readonly measures: ReadonlyMap<string, LevelMeasure>;
}

function measuredLevels({
  levels,
  measures,
}: MeasuredLevelsParams): MeasuredLevel[] {
  const measured: MeasuredLevel[] = [];
  for (const level of levels) {
    const measure = measures.get(level.key);
    if (measure !== undefined) {
      measured.push({ level, measure });
    }
  }
  return measured;
}

export interface PrintSource {
  readonly document: ProcessDocument;
  /** O nível aberto na tela, que já vem marcado; sem ele, o processo principal. */
  readonly openPath?: ProcessPath;
  /** O que a execução diz de cada etapa; sem isso, o desenho sai sem marca. */
  readonly run?: StepStates;
}

/**
 * O estado da janela de impressão: os níveis e o papel escolhidos, a medida de cada nível e as folhas que resultam.
 *
 * WHY: o desenho é o de quando a janela abriu; a execução em andamento muda por baixo, e cada mudança recomeçaria a
 * medida e trocaria as folhas durante a impressão.
 *
 * NOTE: `unmeasured` são os níveis que ainda precisam ser desenhados fora da tela para medir.
 */
export function usePrintDialog({
  document,
  openPath = MAIN_PROCESS,
  run,
}: PrintSource) {
  const [levels] = useState(() => printLevels({ document, run }));
  const [chosen, setChosen] = useState<ReadonlySet<string>>(
    () => new Set([levelKey(openPath)]),
  );
  const [format, setFormat] = useState(DEFAULT_FORMAT);
  const [measures, setMeasures] = useState<ReadonlyMap<string, LevelMeasure>>(
    () => new Map(),
  );
  const [phase, setPhase] = useState<PrintPhase>('idle');
  const [failed, setFailed] = useState(false);

  const picked = useMemo(
    () => levels.filter((level) => chosen.has(level.key)),
    [levels, chosen],
  );
  const emptyLevels = picked.filter((level) => level.graph.nodes.length === 0);
  const waiting = picked.filter(
    (level) => level.graph.nodes.length > 0 && !measures.has(level.key),
  );
  const plan = useMemo(() => {
    const measured = measuredLevels({ levels: picked, measures });
    return printPlan({ levels: measured, format });
  }, [picked, measures, format]);

  const isMeasuring = !failed && waiting.length > 0;
  useDeadline({
    active: isMeasuring || phase === 'preparing',
    onExpire: () => {
      setFailed(true);
      setPhase('idle');
    },
  });

  function addMeasure(measure: LevelMeasure) {
    setMeasures((current) => new Map(current).set(measure.key, measure));
  }

  function chooseLevel({ key, chosen: isChosen }: LevelChoice) {
    const next = new Set(chosen);
    if (isChosen) {
      next.add(key);
    } else {
      next.delete(key);
    }
    setChosen(next);
    setFailed(false);
  }

  const isTooLong = plan.sheets.length > MAX_SHEETS;
  const hasPlan = !failed && !isMeasuring && plan.sheets.length > 0;
  return {
    levels,
    chosen,
    format,
    plan,
    phase,
    failed,
    emptyLevels,
    isMeasuring,
    isTooLong,
    hasPlan,
    canPrint: hasPlan && !isTooLong && phase === 'idle',
    unmeasured: failed ? [] : waiting,
    addMeasure,
    chooseLevel,
    changeFormat: setFormat,
    print: () => setPhase('preparing'),
    startPrinting: () => setPhase('printing'),
    finishPrinting: () => setPhase('idle'),
    retry: () => setFailed(false),
  };
}

export type PrintDialogState = ReturnType<typeof usePrintDialog>;
