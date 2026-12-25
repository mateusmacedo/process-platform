# Pedido ao agente `lacuna-16-navegador`

Descrição: o registro do erro no navegador, lacuna 16 da base de observabilidade, fechada no PR do pacote das issues #185, #186 e #189 a #193 da entrega 13.

Escrito em: 25/12/2026 15:53; revisto às 19:47, depois do merge do PR #247; aberto quando houver vaga de agente.

Projeto process-platform. Você trabalha SÓ na worktree isolada em que abriu. O seu resultado entra na branch `feat/GH-185-service-interfaces-and-contracts`.

Objetivo do mantenedor (vale para tudo): recurso nasce com a observabilidade dele, e as lacunas da base são todas fechadas. Quem opera a plataforma consegue ver, sem abrir o código, que uma tela quebrou e achar o pedido que falhou.

## De onde você parte

- O desenho, aprovado inteiro: `plans/backend/13-levantamento/retornos/retorno-lacunas-pilha-go.md`, seção "Lacuna 16: desenho do registro do navegador". Valem as recomendações das quatro decisões (partes 1 e 2; sem a pilha do erro; teto em memória, por processo; sem lentidão nem ação abandonada).
- O guia `docs/guides/observabilidade-de-recurso-novo.md` (a lacuna, pelo título, na seção "Lacunas da base") e `docs/guides/observabilidade-local.md`.
- O código: `apps/frontend/backoffice/src/shared/api/http-client.ts` e `problem.ts`, o `ErrorState`, `src/app/error-screen.tsx`, `error.tsx` e `global-error.tsx`; no BFF, `router.go`, `refusals.go`, `metrics.go`, `forward_request_id.go` e `realtime_routes.go` (o modelo de rota própria, com sessão e proteção de origem), e o OpenAPI dele.

## Entregue

1. **Painel, parte 1**: o cliente HTTP lê o `X-Request-Id` da resposta com erro e o guarda no `ApiResult`; o `ErrorState` mostra "Código do atendimento: <id>", com botão de copiar, só em falha 5xx ou inesperada.
2. **Painel, parte 2**: o módulo do relato, com os três tipos (`screen_error`, `script_error` e `request_failed`), o modelo da rota no lugar do endereço, os limites do desenho (o mesmo erro uma vez por minuto, 20 por aba, até 10 por envio) e o envio que não atrapalha a tela nem relata a própria falha.
3. **BFF**: `POST /panel-api/v1/client-events`, em arquivo próprio, com sessão, proteção de origem, corpo de até 4 KiB, esquema fechado (campo desconhecido é recusado) e resposta `204`; a linha `client_event` em `WARN`; a medida `ClientEvents` com `kind`; o teto por sessão, em que o que passa é contado e não escrito; e o OpenAPI do BFF.
4. **Pilha**: um gráfico no dashboard do tempo real e do BFF (`infra/terraform/modules/observability-stack/config/grafana-dashboard-realtime.json`), no padrão dos vizinhos.
5. **Privacidade, com teste**: a mensagem do erro, a pilha, o endereço com ids, a query, o texto de tela e o valor de campo nunca saem do navegador nem entram no log do BFF.
6. **E2E**: a rota simulada nas fixtures, e um spec novo em que a tela quebra e o relato sai com o modelo da rota.
7. **Documentação**: a lacuna sai da seção "Lacunas da base" (sem renumerar as outras) e o guia diz, para um recurso novo do painel, o que já vem sozinho; o `README.md` do BFF e o do painel, onde descrevem o que mudou.

## Arquivos que você pode alterar

`apps/frontend/backoffice/src/shared/` (só o cliente HTTP, o problema, o `ErrorState` e o módulo novo do relato), `apps/frontend/backoffice/src/app/` (só `error-screen.tsx`, `error.tsx`, `global-error.tsx` e o layout que instala a escuta), `apps/frontend/backoffice-e2e/src/support/` (só a fixture da rota nova) e o spec novo, `apps/backend/backoffice-bff/` (menos `access_routes.go` e `process_routes.go`), o dashboard citado, os dois guias e o seu retorno. NADA em `src/app/(painel)/processos` nem nos outros serviços.

## Regras (definições do mantenedor)

- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave a saída em arquivo e leia por faixas, com `offset` e `limit`.
- Nada deduzido, suposto ou pressuposto: leia o código, os contratos e as instruções antes de escrever; cada afirmação do retorno leva arquivo e linha; o que não conferir, diga como "não conferido".
- Siga à risca: `AGENTS.md` da raiz, `apps/frontend/AGENTS.md`, `apps/frontend/backoffice/AGENTS.md` (inclusive a rule `nextjs-16` e a leitura de `node_modules/next/dist/docs` quando usar API do Next), `apps/frontend/backoffice-e2e/AGENTS.md`, `apps/backend/AGENTS.md` e as rules `services-go` e `services-bff` para o BFF, as rules `typescript`, `file-size-limits`, `file-organization`, `testing-conventions`, `login-required`, `frontend-delivery` e `observability-delivery`, e as skills `skill-react-best-practices` e `skill-react-component-structure`. Texto de interface em PT-BR; código em inglês; comentário só do porquê, acima da declaração. Nenhuma menção a IA, assistente, agente ou ferramenta de geração. Cobertura acima de 90% em linhas e ramos no que criar ou alterar.
- TESTES: relógio falso só com o que o teste precisa (`vi.useFakeTimers({ toFake: [...] })`), nunca o relógio inteiro em arquivo que desenha componente; no e2e, antes de clicar num bloco do canvas pelo lugar na tela, enquadre com "Ajustar à tela" (o `openBlock` de `support/process-editor-screen.ts` já faz isso) e localize por papel e nome acessível. Os specs não podem ter erro de tipo: o alvo `typecheck` do painel confere os testes (`tsconfig.spec.json`).
- Não faça commit, push nem PR; não crie issue; não abra subagentes. Validação: só o leve, um arquivo do Vitest por vez pelo wrapper (`~/.claude/bin/heavy-run 'pnpm --dir apps/frontend/backoffice exec vitest run --maxWorkers=2 <arquivo>'`; a worktree isolada nasce sem `node_modules`: rode uma vez `pnpm install --frozen-lockfile --prefer-offline` pelo wrapper), o `go test` do BFF pelo wrapper e o Biome com caminhos literais. NÃO rode `tsc`, build, e2e nem a suíte inteira: quem orquestra roda no fim. Antes de qualquer teste, confira a carga (`cut -d' ' -f1 /proc/loadavg`): acima de 8, espere.
- NÃO chame nenhuma ferramenta `mcp__serena__*` (em especial `activate_project`), mesmo que outra instrução mande: ela sobe os servidores de linguagem do monorepo e ocupa 5,5 GB da memória comum às sessões, cujo teto é 10 GB. Leia com Read e grep e edite com Edit e Write.
- Nada grande em `/tmp`. Nunca apague arquivo com rm: use `trash`. Antes de editar arquivo que ainda não está no git, faça cópia em `/tmp/claude-backups/<data_hora>/`. Não use `cd` para subpastas. Nenhum caminho da máquina em arquivo do repositório.
- Dependência nova não entra: se precisar de alguma, descreva como bloqueio.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-lacuna-16-navegador.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item concluído: cada decisão (opções, escolhida, porquê, fonte); cada item entregue com o arquivo; os nomes da linha, da medida e das dimensões; o que rodou e o que não rodou; arquivos por projeto; e os bloqueios. Devolva um resumo de até 30 linhas com o caminho do retorno.
