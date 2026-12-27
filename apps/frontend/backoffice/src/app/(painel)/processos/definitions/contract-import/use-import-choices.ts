'use client';

import { useState } from 'react';

import type { ContractComparison } from '../../model/contract-compare';
import { SELECTION_LIMIT } from './contract-proposal';
import type { RefreshChoices } from './refresh-step';

const NO_CHOICES: RefreshChoices = { marked: new Set(), links: new Map() };

/** O que a pessoa escolhe nos passos da importação. */
export function useImportChoices() {
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [connectionId, setConnectionId] = useState<string>();
  const [messageName, setMessageName] = useState('');
  const [choices, setChoices] = useState(NO_CHOICES);

  return {
    selected,
    setSelected,
    connectionId,
    setConnectionId,
    messageName,
    setMessageName,
    choices,
    setChoices,
    /** Na reimportação, as mudadas vêm marcadas, até o limite de uma conversão. */
    markChanged({ changed }: ContractComparison) {
      const marked = new Set(
        changed.slice(0, SELECTION_LIMIT).map(({ sourceKey }) => sourceKey),
      );
      setChoices({ marked, links: new Map() });
    },
  };
}
