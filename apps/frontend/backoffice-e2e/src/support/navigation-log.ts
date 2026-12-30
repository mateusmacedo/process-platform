import type { ConsoleMessage, Page, Request, TestInfo } from '@playwright/test';

const MARK = '[navigation-log]';

// WHY: em texto porque roda no navegador, antes dos scripts do painel; assim o registro vê o `popstate` mesmo quando o
// painel o segura.
const TELL_HISTORY = `
  addEventListener('popstate', (event) => {
    const keys = Object.keys(event.state ?? {}).join(',');
    console.debug('${MARK} popstate ' + location.search + ' state=' + keys);
  }, true);
  addEventListener('beforeunload', () => {
    console.debug('${MARK} beforeunload ' + location.search);
  }, true);
`;

/**
 * Anota os documentos carregados e os voltares e avançares da página, e os anexa ao teste que falhar.
 *
 * WHY: um documento carregado no meio do teste não deixa rastro na tela, e o rastro completo do Playwright só é gravado
 * no reenvio, que costuma passar.
 */
export async function recordNavigations(
  page: Page,
  testInfo: TestInfo,
): Promise<() => Promise<void>> {
  const lines: string[] = [];
  const noteDocument = (request: Request) => {
    if (request.isNavigationRequest() && request.frame() === page.mainFrame()) {
      lines.push(`document ${request.url()}`);
    }
  };
  const noteHistory = (message: ConsoleMessage) => {
    if (message.text().startsWith(MARK)) {
      lines.push(message.text().slice(MARK.length + 1));
    }
  };
  page.on('request', noteDocument);
  page.on('console', noteHistory);
  await page.addInitScript(TELL_HISTORY);

  return async () => {
    if (testInfo.status === testInfo.expectedStatus) {
      return;
    }
    await testInfo.attach('navigations', {
      body: lines.join('\n'),
      contentType: 'text/plain',
    });
  };
}
