import { expect } from '@playwright/test';

import {
  isAssistanceCall,
  isBoardCall,
  isProcessCall,
  isRunCall,
  isTaskCall,
  type PanelCall,
} from './support/panel-api-routes';
import { test } from './support/session-test';

const ORIGIN = 'http://127.0.0.1:3000';
const WORKSPACE_PREFIX = '/panel-api/v1/workspaces/ws-e2e';

type CallRow = readonly [method: string, path: string];

const RUN_CALLS: readonly CallRow[] = [
  ['GET', '/runs'],
  ['GET', '/runs/run-1'],
  ['GET', '/runs/run-1/timeline'],
  ['GET', '/runs/run-1/children'],
  ['POST', '/runs/run-1/pauses'],
  ['POST', '/runs/run-1/signals'],
  ['GET', '/incidents?state=open'],
  ['POST', '/runs/run-1/incidents/incident-1/resolutions'],
  ['GET', '/cards/card-1/runs'],
  ['GET', '/boards/board-1/start-subscriptions'],
];

const PROCESS_CALLS: readonly CallRow[] = [
  ['GET', '/processes'],
  ['GET', '/node-types'],
  ['GET', '/activity-types'],
  ['POST', '/schema-conversions'],
  ['POST', '/processes/process-1/contract-readings'],
  ['GET', '/connections'],
  ['POST', '/connections'],
  ['PATCH', '/connections/connection-1'],
  ['DELETE', '/connections/connection-1'],
  ['GET', '/partners?type=role'],
  ['POST', '/partners'],
  ['GET', '/partners/partner-1'],
  ['PATCH', '/partners/partner-1'],
  ['DELETE', '/partners/partner-1'],
];

const ASSISTANCE_CALLS: readonly CallRow[] = [
  ['GET', '/assistance/settings'],
  ['PUT', '/assistance/settings'],
  ['GET', '/assistance/suggestions?state=open'],
];

const BOARD_CALLS: readonly CallRow[] = [
  ['POST', '/cards/card-1/runs'],
  ['GET', '/cards/card-1'],
  ['GET', '/boards/board-1'],
];

function panelCall([method, path]: CallRow): PanelCall {
  return { method, url: new URL(`${ORIGIN}${WORKSPACE_PREFIX}${path}`) };
}

test.describe('simulação: de quem é cada chamada do painel', () => {
  for (const row of RUN_CALLS) {
    test(`${row[0]} ${row[1]} é do run, e só dele`, () => {
      const call = panelCall(row);

      expect(isRunCall(call)).toBe(true);
      expect(isBoardCall(call)).toBe(false);
      expect(isProcessCall(call)).toBe(false);
      expect(isTaskCall(call)).toBe(false);
    });
  }

  for (const row of PROCESS_CALLS) {
    test(`${row[0]} ${row[1]} é do process, e só dele`, () => {
      const call = panelCall(row);

      expect(isProcessCall(call)).toBe(true);
      expect(isBoardCall(call)).toBe(false);
      expect(isRunCall(call)).toBe(false);
      expect(isTaskCall(call)).toBe(false);
    });
  }

  for (const row of ASSISTANCE_CALLS) {
    test(`${row[0]} ${row[1]} é do assistance, e só dele`, () => {
      const call = panelCall(row);

      expect(isAssistanceCall(call)).toBe(true);
      expect(isBoardCall(call)).toBe(false);
      expect(isProcessCall(call)).toBe(false);
      expect(isRunCall(call)).toBe(false);
      expect(isTaskCall(call)).toBe(false);
    });
  }

  for (const row of BOARD_CALLS) {
    test(`${row[0]} ${row[1]} é do board`, () => {
      const call = panelCall(row);

      expect(isBoardCall(call)).toBe(true);
      expect(isRunCall(call)).toBe(false);
    });
  }
});
