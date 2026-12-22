# GH-81: relatório de decisões

Relatório da issue [#81](https://github.com/mateusmacedo/process-platform/issues/81), "Alinhar documentação, comentários e textos de tela apontados pelo Escoteiro", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-81-documentacao-e-textos-de-tela.md](./GH-81-documentacao-e-textos-de-tela.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                                 | Escolha                                                                                                                                                                                  |
| ---------------- | --------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                                                             | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                               |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                                                   | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 2, com #83, #79, #80 e #78 (prova no Floci e decisões do mantenedor) |
| 22/12/2026 00:07 | Como seguir daqui em diante                                                             | Seguir até todas as issues entrarem na `main` pelos caminhos recomendados, registrando tudo, sem interromper mais a entrega com perguntas                                                |
| 22/12/2026 00:05 | Os dois links do ADR 0018 para a pasta `apps/frontend/backoffice-mock/`, que não existe | Aprovar a recomendação: os dois links viram texto em código, sem reescrever o ADR (decisão 10 das 11 do PR 2)                                                                            |
| 22/12/2026 00:05 | A observação do "repetir" sem lugar na tela (A8)                                        | Aprovar a recomendação: vira issue própria e não muda nesta entrega (decisão 11 das 11 do PR 2)                                                                                          |

## Escolhidas pelo caminho recomendado

### Como corrigir o ADR 0021 (22/12/2026, 00:15)

- **Questão**: o ADR 0021 (linhas 15 e 71) diz que o painel chama a API pelo navegador e que alcança o BFF só por `/auth/*`, mas hoje a API passa pelo BFF em `/panel-api/*`. O ADR é `Aceito`.
- **Opções**: 1) reescrever as duas linhas no tempo presente, com link para o ADR 0023 (e o 0045 no tempo real), sem tocar na seção Decisão; ganha: cumpre a regra "ADR descreve o que está em vigor" e o ADR deixa de contradizer o código; 2) só acrescentar uma nota apontando o ADR 0023; perde: o texto errado continua no corpo; 3) deixar como está; perde: a divergência que a issue aponta.
- **Escolhida**: 1. **Fonte**: `docs/adr/README.md:12-19` (definição do mantenedor de 02/12/2026: o texto do ADR é atualizado na mesma entrega), `docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md:22-32` e o rewrite `/panel-api/:path*` em `apps/frontend/backoffice/next.config.js:35`.

### O ADR 0002 e o comando do reset (22/12/2026, 00:15)

- **Questão**: `pnpm nx reset infra-local` aparece no `README.md:168`, no ADR 0002 (linha 30) e em `docs/onboarding/local-aws-floci.md:11`; `nx reset` é o comando do Nx que limpa cache e daemon, e o alvo do projeto é `reset`. A issue não cita a linha 162 do guia do Floci, que repete o erro.
- **Opções**: 1) trocar por `pnpm nx run infra-local:reset` nos quatro pontos, o ADR 0002 no lugar (mesma regra do ADR 0021); ganha: o comando passa a apagar o volume, como o texto diz; 2) só os três pontos da issue; perde: a linha 162 do guia continua errada.
- **Escolhida**: 1. Não mudam `README.md:219` e `docs/guides/nx-tarefas.md:72`, onde `pnpm nx reset` (cache do Nx) está certo. **Fonte**: alvo `reset` em `infra/local/project.json` (`down -v`, remoção dos volumes `floci-aws-playground-*`, subida e bootstrap), `infra/local/README.md:18` e `docs/guides/ordem-de-implantacao.md:63`, que já usam a forma certa.

### A linha 3 do AGENTS.md da raiz (22/12/2026, 00:15)

- **Questão**: o `AGENTS.md` da raiz descreve o `backoffice-bff` só como "o BFF que cuida da sessão do painel", mas ele também traduz `/access/*`, repassa `/panel-api/v1/workspaces/*` e serve o SSE. O arquivo está no teto de 200 linhas.
- **Opções**: 1) trocar só o trecho da linha 3, sem linha nova; ganha: o escopo fica certo e o teto continua cumprido; 2) acrescentar uma frase ou linha sobre o BFF; perde: passa do teto de 200 linhas; 3) deixar; perde: a divergência que a issue aponta.
- **Escolhida**: 1, com o link para o ADR 0023. A mesma linha diz que `board`, `process`, `run` e `task` têm "por ora só a rota mínima", o que também está desatualizado; fica fora desta entrega e vai para os achados do Escoteiro. **Fonte**: `apps/backend/backoffice-bff/README.md:14-16`, ADR 0023 (linhas 22-32) e o teto de `tools/ai/check-instructions.mjs`.

### Módulos e envs do Terraform no README e no panorama (22/12/2026, 00:15)

- **Questão**: o `README.md:24` diz 8 módulos e 2 envs de Terraform; o estado atual é 16 módulos e 5 envs. A issue não cita o `docs/architecture/overview.md:139`, que repete "8 módulos" e `envs/local/{platform,services}`.
- **Opções**: 1) corrigir os dois, com os nomes reais dos cinco envs; ganha: os três documentos (`infra/terraform/AGENTS.md`, ADR 0011 e os dois) voltam a concordar; 2) só o `README.md`; perde: o panorama continua dizendo o número antigo.
- **Escolhida**: 1. No panorama, "o resto da árvore" passa a ser o que a árvore planejada ainda não tem (`bootstrap`, `edge` e os demais estágios), que é o que o ADR 0011 deixa por gatilho. **Fonte**: `ls infra/terraform/modules` (16) e `infra/terraform/envs/local` (backoffice, data, platform, services, temporal), `infra/terraform/AGENTS.md:3` e `docs/adr/0011-estrutura-profissional-do-terraform.md` (seção Decisão).

### Os dois links do ADR 0018 (22/12/2026, 00:16)

- **Questão**: o ADR 0018 (linhas 25 e 33) liga a `apps/frontend/backoffice-mock/`, pasta que saiu do repositório. O ADR está `Substituído` e diz que o texto abaixo do status é o registro da decisão original; o `docs/adr/README.md` pede atualizar o que o ADR cita (linha 16) e não reescrever o substituído (linha 18).
- **Opções**: 1) trocar os dois links por texto em código, sem link, e não tocar no resto; ganha: o ADR sem link morto e sem reescrever a decisão; perde: a navegação até o arquivo (que não existe mais); 2) apontar para o último commit que ainda tinha a pasta; perde: depende de URL de commit; 3) deixar como está; perde: dois links quebrados; 4) reescrever o parágrafo para o estado atual; perde: contraria o status `Substituído`.
- **Escolhida**: 1 (decisão do mantenedor de 22/12/2026 00:05, a recomendação aprovada, na tabela acima). Mudaram só as duas ocorrências; o restante do ADR ficou como estava. **Fonte**: `docs/adr/0018-contrato-openapi-e-mock-da-api-do-backoffice.md:3`, `docs/adr/README.md:12-19` e o ADR 0028 (linha 16), que registra a saída da pasta.
- **Pendência de convenção**: o `docs/adr/README.md` se contradiz para o ADR já substituído (linha 16 manda atualizar o que ele cita; linha 18 manda não reescrevê-lo). A decisão acima resolve o caso do ADR 0018, mas a regra geral continua sem texto; fica para o mantenedor decidir o texto (lacuna de convenção, registrada em "Pendências").

### As skills de DDD e de Go (22/12/2026, 00:16)

- **Questão**: `skill-ddd/references/go.md:3` diz que o repositório não tem domínio de negócio; a `skill-go` (`SKILL.md:123`) tem um comentário dentro do corpo de `newLogger`. A issue não cita `skill-ddd/SKILL.md:9`, que repete a afirmação ("só o `access` tem domínio", "o `backoffice-bff` só cuida da sessão", "o que o `access` ainda não tem (evento de domínio e relógio)").
- **Opções**: 1) corrigir o `go.md` e o `SKILL.md:9` juntos; ganha: a skill deixa de se contradizer; 2) só o `go.md`; perde: a skill continua com a afirmação falsa no cabeçalho. Para o comentário da `skill-go`: a) subir para acima da declaração, com `NOTE:`; ganha: cumpre a rule de higiene; b) apagar; perde: some o motivo do valor padrão.
- **Escolhida**: 1 e a. No `SKILL.md:9`, a frase do "ainda não tem" saiu, porque o `access-core` já usa `Clock` (`InvitePerson.java`, `DeleteWorkspace.java`) e o `board-core` tem fatos de domínio. Os outros achados do mesmo arquivo (comentário no corpo de `main` nas linhas 80 e 81, o código comentado da linha 129 e `references/erros-context-concorrencia.md:26`) ficam fora, nos achados do Escoteiro. **Fonte**: `apps/backend/backoffice-bff/internal/core` (`session.go`, `relay.go`, `changes.go`, `watch.go`), `apps/backend/activity-worker/internal/core` (`activity.go`, `lease.go`, `runner.go`) e os `core/` de `access`, `board`, `integration`, `process`, `run` e `task`.

### Quem roda os casos de conformidade da CEL (22/12/2026, 00:17)

- **Questão**: `packages/process-cel/README.md:21` e o Javadoc do `CelExpressionEngineConformanceTest` dizem que o Vitest do painel roda os casos de conformidade; o `packages/contracts/README.md:98` e o ADR 0019 (linhas 3 e 55) dizem que só o JUnit os roda, porque o painel deixou de ter o adaptador CEL. A issue não cita o `packages/contracts/README.md:7`, que repete a versão antiga.
- **Opções**: 1) corrigir os três trechos, com o Javadoc em no máximo 6 linhas (limite do hook de higiene) depois do Spotless; ganha: os documentos concordam com o ADR e com o código; 2) só os dois da issue; perde: o `contracts/README.md` continua se contradizendo (linha 7 contra linha 98).
- **Escolhida**: 1. **Fonte**: `git grep expression-cases` (só o teste Java consome o arquivo), ADR 0019 (linhas 3 e 55) e `packages/contracts/README.md:98`.

### O horário do relatório de métricas (22/12/2026, 00:17)

- **Questão**: o `docs/guides/github.md` diz que o relatório roda "toda segunda-feira, às 9h UTC", mas os horários reais dos runs agendados são outros. A issue cita a linha 107; a frase está na linha 108.
- **Opções**: 1) manter o cron como horário programado e avisar no guia do atraso, com os dois casos observados e o `workflow_dispatch` como saída; ganha: o guia passa a dizer o que acontece, sem mexer em `.github/`; perde: o atraso continua; 2) também trocar o minuto do cron (por exemplo `17 9 * * 1`), que é o que a documentação do GitHub recomenda; perde: mexe em `.github/workflows`, pede `tools/lint-actions.sh` e foge do escopo de documentação, e o atraso observado (de horas) é maior do que o da hora cheia sozinha explicaria.
- **Escolhida**: 1; o minuto do cron fica como sugestão de issue pequena de CI, se os atrasos continuarem (em "Pendências"). A edição ficou dentro da linha 108, sem linha nova, porque a linha 103 e as vizinhas (a regra da métrica) são de outra issue. **Fonte**: `.github/workflows/engineering-metrics.yml:8`; os runs reais (`gh api repos/mateusmacedo/process-platform/actions/workflows/engineering-metrics.yml/runs`: schedule de 15/12/2026 às 06:22Z, dispatch de 21/12 às 12:22Z e schedule de 21/12 às 18:44Z); e a documentação do GitHub, "Events that trigger workflows", seção `schedule` (o evento pode atrasar em carga alta, que inclui o início de cada hora, e jobs na fila podem ser descartados).

### A confirmação do xychart-beta (22/12/2026, 00:17)

- **Questão**: o guia (linha 133) diz que a confirmação do `xychart-beta` só vem com a primeira publicação; a issue manda registrar se ele renderizou. A issue #38 já foi publicada três vezes.
- **Opções**: 1) deixar a frase como está e registrar a conferência visual como pendente; ganha: não afirma o que ninguém viu; perde: a ressalva continua no guia; 2) trocar por "renderizou" a partir da API; perde: a API só mostra que o GitHub reconheceu o bloco `mermaid` (`bodyHTML` com `data-type=mermaid`), e a renderização acontece no navegador, que esta execução não abre.
- **Escolhida**: 1. A linha 133 não muda. **Fonte**: `docs/guides/github.md:133` e a issue #38. Pendência para quem abre a página: ver as figuras de https://github.com/mateusmacedo/process-platform/issues/38 e trocar a frase por fato com data.

### O guia da análise local do Sonar e o cabeçalho do script (22/12/2026, 00:18)

- **Questão**: não há guia da análise local do Sonar em `docs/guides`; o fluxo está só na rule `local-ci-first` e no cabeçalho do `tools/sonar/analyze-branch.sh`, cujo segundo bloco tem 11 linhas (o limite do hook de higiene é 6).
- **Opções**: 1) criar `docs/guides/analise-local-do-sonar.md` (pré-requisitos, comando, o que o delta cobre, metas, como conferir), indexá-lo em `docs/README.md` e reduzir o bloco do cabeçalho a 3 linhas com um `WHY:` que aponta o guia (rationale com mais de 5 linhas vai para `docs/`); ganha: o fluxo tem um lugar só, e o script cumpre o limite; 2) só condensar o cabeçalho; perde: o uso e as flags deixam de estar escritos em qualquer lugar; 3) deixar; perde: o achado.
- **Escolhida**: 1. A ordem foi o guia primeiro e o cabeçalho depois, porque o cabeçalho passa a apontar para ele. O bloco das linhas 163 a 170 (8 linhas, `write_delta_settings`) também passa do limite, mas a issue só cita o cabeçalho: vai para os achados do Escoteiro. O guia não toca nas diferenças entre o `sonar.yml` e o `analyze-branch.sh`: a decisão de documentá-las é da issue #78 (decisão 1 do mantenedor), que pode apontar para este guia. **Fonte**: `tools/sonar/analyze-branch.sh` (fluxo de `main`, linhas 239 a 301), `tools/sonar/check-pull-request.sh:2-6`, `tools/sonar/check-quality-gate.sh:2-5` e `.agents/rules/local-ci-first.md`.

### O WHY do accessTimeout (22/12/2026, 00:19)

- **Questão**: o WHY do `accessTimeout` (`apps/backend/backoffice-bff/cmd/backoffice-bff/main.go:53-55`) diz que, passado o prazo, a sessão responde sem as permissões; o código responde 502 `authorization_unavailable`.
- **Opções**: 1) corrigir só o fim do WHY, mantendo o comentário acima da constante e com 3 linhas; ganha: o comentário passa a dizer o que o código faz; 2) apagar o comentário; perde: some o motivo do prazo de 10 s.
- **Escolhida**: 1. Não há mudança de comportamento. O `metrics.go` não muda (decisão 7 do mantenedor, de 22/12/2026 00:05, da issue #80). **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/auth.go:131-134` (502 `authorization_unavailable`), coberto por `auth_test.go:330-331`.

### Os blocos de comentário acima do limite (22/12/2026, 00:19)

- **Questão**: o hook de higiene limita o bloco contíguo de comentário a 6 linhas (`max_inline_lines`, javadoc incluso). A issue cita três blocos: o de `RunStartRequested` em `CardFact.java` (7 linhas), o javadoc de `closedSteps` em `InterpreterWorkflow.java` (12 linhas, citado como linha 1850; está hoje na linha 1893, depois do reformato da #92) e o cabeçalho do `analyze-branch.sh` (tratado na entrada do guia do Sonar). O `InterpreterWorkflow` tem outros blocos acima do limite, e o `CardFact` também (linhas 6 a 12).
- **Opções**: 1) condensar cada bloco citado a no máximo 6 linhas, localizado por símbolo, e levar o detalhe do `closedSteps` para o README do `run-worker` (rationale com mais de 5 linhas vai para `docs/`); ganha: cumpre o limite sem perder a explicação de cada caso; 2) condensar e apagar o detalhe; perde: o porquê de cada caso de etapa fechada; 3) tratar todos os blocos acima do limite desses arquivos; perde: foge do que a issue cita e mexe em código de outras issues (a #76 e a #80 também editam o `InterpreterWorkflow`).
- **Escolhida**: 1. No `CardFact`, o detalhe do `cardAssignee` já está na descrição do esquema `run.start-requested.v1.json` (linha 144), então nada foi movido. O número de linhas depois do `spotlessApply` é conferido na rodada de validação. **Fonte**: `apps/backend/board/core/.../CardFact.java` (`RunStartRequested`), `apps/backend/run/worker/.../InterpreterWorkflow.java` (`closedSteps`) e o limite de 6 linhas do hook de higiene (`max_inline_lines`), que conta o javadoc também.

### As frases dos dois fatos sem texto no histórico do cartão (22/12/2026, 00:21)

- **Questão**: `run.start-requested.v1` e `card.milestone-applied.v1` aparecem como "Mudança registrada." no histórico do cartão (`fact-text.ts`, `UNKNOWN_FACT`). O `card.milestone-applied.v1` é gravado por dois registros do `board` (`MilestoneApplied`, `result` `applied`, e `MilestoneRefused`, `result` `refused`, com `reason`), e o `CommandRecords` grava como atividade todo fato de cartão.
- **Opções**: 1) um escritor para `run.start-requested.v1` e um para `card.milestone-applied.v1`, que ramifica por `result`, com o motivo da recusa pelo `milestoneRefusalText` (e sem motivo quando o código é desconhecido); ganha: cobre os dois tipos da issue, no estilo dos escritores vizinhos (a coluna pelo nome, o marco entre aspas); 2) escrever os 7 tipos de `CardFact` sem frase (também `card.step-delegated`, `card.step-released`, `card.step-ended`, `card.run-released` e `task.completion-requested`); perde: cinco textos que ninguém pediu, cada um com o formato do corpo para conferir; 3) uma frase só para `card.milestone-applied.v1`; perde: a recusa e a aplicação ficam iguais, e a recusa perde o motivo.
- **Escolhida**: 1. As frases: "Execução do processo solicitada."; "Movido para {coluna} pelo marco \"{marco}\"." (`applied`, que o esquema define como o movimento do cartão para a coluna do marco); "O marco \"{marco}\" não levou o cartão para {coluna}: {motivo}." (`refused`) e, sem motivo conhecido, "O marco \"{marco}\" não levou o cartão para {coluna}.". O texto final em PT-BR fica para a conferência do mantenedor (em "Pendências"). Os outros cinco tipos vão para os achados do Escoteiro. **Fonte**: `packages/contracts/schemas/card.milestone-applied.v1.json` e `run.start-requested.v1.json` (campos do corpo e descrições), `CardFact.java` (`MilestoneApplied`, `MilestoneRefused`, `RunStartRequested`) e `shared/process/milestone-refusals.ts`.

### O rótulo único de carregar a próxima página (22/12/2026, 00:21)

- **Questão**: "Mostrar mais" (`people-screen.tsx:176` e `person-picker.tsx:101`) e "Carregar mais" (as outras listas) nomeiam a mesma ação, carregar a próxima página.
- **Opções**: 1) "Carregar mais" nos dois, a forma que 15 telas, os specs e o e2e já usam (algumas com o substantivo, como "Carregar mais execuções"); ganha: dois botões, dois specs e nenhuma convenção nova; 2) "Mostrar mais" em todas; perde: mexe em 15 telas, em vários specs e em 7 pontos do e2e. A consulta por papel e nome exato (`getByRole('button', { name: 'Carregar mais' })`) não casa com os rótulos que têm o substantivo, então o `PersonPicker` não cria botão homônimo nas telas que o embutem (`members-panel` e `automation-action-row`); conferido nos specs e no e2e (`git grep` por "Mostrar mais" só achou os dois botões e os quatro pontos dos dois specs).
- **Escolhida**: 1 (conventions-first, fonte 2: o código que já existe). Os specs que consultam o botão (`people-screen.spec.tsx` e `workspace-screen.spec.tsx`) mudam junto e cobrem o rótulo. A AGENTS.md do painel não ganha a convenção: não há texto que a peça, e fica como sugestão no relatório. **Fonte**: `git grep` de "Mostrar mais" e de "Carregar mais" em `apps/frontend`.

### O seletor de espaço depois de criar um espaço, A1 (22/12/2026, 00:23)

- **Questão**: depois de criar um espaço, o seletor do cabeçalho só mostra o novo depois de recarregar a página: a tela de espaços chama só `list.reload` (`workspaces-screen.tsx:35`), enquanto renomear e excluir já chamam `session.recheck?.()` (`workspace-rename.tsx:90`, `workspace-delete.tsx:79`).
- **Opções**: 1) no sucesso da criação, recarregar a lista e depois reler a sessão com `session.recheck?.()`, como renomear e excluir; ganha: o seletor mostra o espaço novo sem recarregar, com um teste no molde do `workspace-delete.spec.tsx`; perde: uma leitura de `/me` a mais por criação; 2) deixar e documentar; perde: o comportamento que o Escoteiro apontou continua. Só quem administra a plataforma cria espaço, e o `/me` dele traz todos os espaços (`apps/backend/access/README.md:13` e `:23`), então a releitura mostra o novo.
- **Escolhida**: 1, com o teste "relê a sessão depois de criar". **Fonte**: `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/workspaces-screen.tsx` e `espaco/workspace-delete.spec.tsx` (o molde do teste).

### Os avisos de act do workspaces-screen.spec.tsx, item da #79 (22/12/2026, 00:23)

- **Questão**: dois testes do `workspaces-screen.spec.tsx` terminam antes de a leitura da lista responder: "não envia o formulário com o nome em branco" e, no `WorkspacesPage`, "tem o título da página". O arquivo é desta issue, que faz também o item da #79.
- **Opções**: 1) tornar os dois assíncronos e esperar a lista (o link "Jurídico" no primeiro, o estado vazio "Nenhum espaço de trabalho ainda." no segundo, que lê `{"items":[]}`, normalizado para `nextCursor: null` por `access-contract.ts:189`), com `vi.unstubAllGlobals()` num `afterEach` para não vazar o `fetch` falso se a espera falhar; ganha: o teste espera o que a tela faz e o aviso some; 2) reproduzir o aviso antes de editar, como o mapa sugere; perde: pede uma rodada de teste a mais, e a regra de validação do projeto é uma rodada única por agente (o aviso é conferido na rodada final: sem "not wrapped in act" na saída); 3) silenciar o aviso; perde: esconde a causa.
- **Escolhida**: 1, e a conferência do aviso na rodada final. **Fonte**: `workspaces-screen.spec.tsx` (os dois testes, hoje nas linhas 247 e 262) e o item de act da issue #79.

### As colunas da tabela de Conexões, A2 (22/12/2026, 00:24)

- **Questão**: a tabela de Conexões (`connection-table.tsx`) mostra nome, tipo, destino, capacidade e segredo, mas o formulário edita também "Chamadas por minuto" e "Domínios de destinatário permitidos" (`connection-form-fields.tsx`); a tabela não os mostra. A issue manda reconferir; o item continua valendo. É mudança visível dentro de uma issue `Docs`, e o e2e `connections.spec.ts` confere a lista exata de células da linha.
- **Opções**: 1) acrescentar as colunas "Chamadas por minuto" e "Domínios" depois de "Capacidade", no mesmo PR, com o teste da tela e o ajuste do e2e; "Domínios" diz "Não se aplica" na conexão HTTP (como o texto do segredo), "Qualquer destinatário" no e-mail com lista vazia (o texto de ajuda do formulário: "Vazio aceita qualquer destinatário") e a lista separada por vírgula nos demais; ganha: a tabela mostra o que o formulário edita e a issue fecha; perde: o e2e muda e não roda nesta entrega; 2) abrir issue de melhoria e deixar a tabela como está; perde: o achado fica aberto, e a issue o lista no escopo e pede texto de tela com teste.
- **Escolhida**: 1 (recomendação do mapeamento, e o item não é só do mantenedor). As colunas novas vêm depois de "Capacidade": o `nth(3)` do e2e (`connections.spec.ts:109`, a capacidade) continua certo, e a lista exata das células do e2e (linha 64) ganha os dois valores. O e2e é do lote final de quem orquestra: fica registrado em "Pendências" que `connections.spec.ts` mudou e precisa rodar. **Fonte**: `connection-table.tsx:30-40`, `connection-contract.ts:32-34`, `connection-form-fields.tsx:187` e `:199`, e `backoffice-e2e/src/connections.spec.ts:64-71`.

### A dica de string(int(...)) para número na CEL, A5 (22/12/2026, 00:25)

- **Questão**: o relatório da conferência da entrega 07 registrou que `string(<dado numérico>)` escreve "200.0" e `string(int(<dado>))` escreve "200", mas nenhum caso de `expression-cases.json` o prova (`git grep` por `string(` não acha nada no repositório) e nenhuma tela ou documento traz a dica.
- **Opções**: 1) primeiro o caso de conformidade (dois casos, rodados pelo JUnit do `process-cel`), depois uma linha em "Dados disponíveis" (`available-data.tsx`, com um spec novo, porque o componente não tem) e uma frase no README do painel; ganha: a dica só diz o que o repositório prova; perde: um spec e um caso novos; 2) só no README do painel, sem texto na tela; perde: a pessoa que escreve a expressão não vê a dica onde a escreve; 3) não escrever a dica; perde: a pessoa continua tropeçando em "200.0".
- **Escolhida**: 1 (recomendação do mapeamento; o item não é só do mantenedor). Os valores esperados dos dois casos são os do relatório da entrega 07 e **só valem se o JUnit os confirmar na rodada final**: se o resultado for outro, o caso e o texto da dica se corrigem pelo que o teste mostrar, e a dica não fica no repositório sem o caso verde. No mesmo arquivo, a `description` ainda diz que o adaptador do painel roda os casos; é a mesma divergência do `contracts/README.md`, e foi corrigida junto. **Fonte**: `packages/contracts/conformance/expression-cases.json` (um só caso com `int(`, o da divisão por zero), ADR 0019 (linha 25, todo inteiro escrito é decimal) e o relatório de decisões da entrega 07.

### Como validar (22/12/2026, 00:27)

- **Questão**: a issue pede `pnpm format:check` e `node tools/ai/check-instructions.mjs`; os alvos do CI e o e2e são de quem orquestra, e cada agente roda uma vez, no fim, só o que mudou, num comando só.
- **Opções**: 1) uma rodada pelo `heavy-run`, sob a trava: `biome check --write` nos arquivos alterados (Markdown, JSON, TS e TSX, sem `.agents/`), `spotlessApply` de `board-core`, `process-cel` e `run-worker`, o `CelExpressionEngineConformanceTest` (prova os dois casos novos de CEL) e os specs do painel que mudaram e os que consomem o que mudou (`PersonPicker`, `AvailableData`, a tabela de Conexões e o histórico do cartão), mais as checagens leves fora do `heavy-run` (`check-instructions`, `check-floci-only`, `gofmt -l`, `bash -n`, `wc -l AGENTS.md`); ganha: cobre o que a issue muda sem a suíte inteira; 2) `nx affected` de lint, typecheck, test e build; perde: é o alvo do CI, de quem orquestra, uma vez por lote; 3) reproduzir antes o aviso de act (como o mapa pede); perde: uma rodada a mais.
- **Escolhida**: 1. Não rodam o e2e (`connections.spec.ts` mudou) nem o Sonar, que são do lote final de quem orquestra. **Fonte**: critérios de aceite da issue #81, `AGENTS.md` da raiz (comandos de validação) e a rule `agent-orchestration`.

### A rodada de validação parou na guarda do filtro (22/12/2026, 00:48)

- **Questão**: a primeira rodada passou no Biome (4 arquivos corrigidos), no `spotlessApply` dos três projetos Java e no JUnit da CEL, e parou na guarda do filtro do Vitest (`specs a rodar: 0`, saída 3), antes de rodar qualquer spec do painel.
- **Opções**: 1) investigar por que a lista veio vazia, com o `vitest list --filesOnly` dos filtros, e repetir só a parte do Vitest; ganha: não roda a suíte inteira por engano e não repete o Gradle; 2) tirar a guarda e rodar o comando; perde: se o filtro não chegasse ao Vitest, a suíte inteira rodaria, o que a regra de recursos proíbe; 3) repetir tudo; perde: repete o Gradle sem motivo.
- **Escolhida**: 1. Duas sondagens com o `list` (fora da trava, sem rodar teste) mostraram que o filtro chegava ao Vitest e que a saída padrão do Nx escondia a lista; a segunda rodada usou `--output-style=static`: 20 arquivos, 234 testes, todos passaram, e o Biome sem correção. **Fonte**: saída do `nx test backoffice` com e sem `--output-style=static`.

### O que a validação confirmou das conferências adiadas (22/12/2026, 00:48)

- **Casos da CEL**: o `CelExpressionEngineConformanceTest` rodou 76 casos, sem falha, e o relatório de teste do Gradle traz os dois casos novos pelo nome ("escreve um dado numérico como decimal ao convertê-lo em texto" e "escreve o inteiro quando o dado numérico passa por int antes do texto"): `string(dado)` escreve "3.0" e `string(int(dado))` escreve "3", como o relatório da entrega 07 dizia. A dica ficou.
- **Comentários**: depois do `spotlessApply`, os blocos de `RunStartRequested`, de `closedSteps` e do javadoc do teste de conformidade têm 6 linhas, e o cabeçalho do `analyze-branch.sh` tem 3.
- **Avisos de act**: a saída da rodada tem um aviso "not wrapped in act" só do `PeopleScreen` (`people-screen.spec.tsx`), e nenhum do `WorkspacesScreen` nem do `WorkspacesPage`. O do `PeopleScreen` não é desta entrega (o spec só mudou o rótulo do botão) e vai para os achados do Escoteiro.
- **Tipo dos commits**: `fix(backoffice)` para o conjunto dos textos de tela, `test(contracts)` para os casos novos da CEL e `docs` para o resto; o `nx release` lê o tipo. Opções: `fix` ou `feat` (as colunas de Conexões são visíveis ao usuário); escolhida `fix`, porque a issue trata tudo como alinhamento ao código atual.

### Outros textos iguais que a entrega não tratou (22/12/2026, 00:48)

- **Questão**: a busca por "Vitest do painel" e "adaptador do painel" achou mais três comentários de Java com a mesma divergência da CEL, fora da lista da issue: o `WHY` de `packages/process-cel/build.gradle` ("a fonte única que o Vitest do painel também lê"), `CelExpressionEngine.java:37` ("como no adaptador do painel") e `FailureMessages.java:13` ("os textos são os do adaptador do painel"). A frase "o BFF que cuida da sessão" também está em `apps/backend/AGENTS.md:3` e na rule `services-bff`.
- **Opções**: 1) deixar para os achados do Escoteiro, sem tocar; ganha: o escopo da issue fica como pedido e não pede outra rodada de Java; 2) corrigir junto; perde: aumenta o escopo e a validação.
- **Escolhida**: 1. **Fonte**: `git grep` por "Vitest" com CEL e por "adaptador do painel".

## Pendências

- **Conferência visual do `xychart-beta`**: abrir a issue [#38](https://github.com/mateusmacedo/process-platform/issues/38) no navegador e, se as figuras renderizaram, trocar a frase da linha 133 do `docs/guides/github.md` por fato com data; se não, manter a tabela e abrir o ajuste em `tools/ai/github/metrics-markdown.mjs`.
- **Texto das frases novas**: as frases do histórico do cartão, as colunas da tabela de Conexões e a dica da CEL estão em PT-BR por escolha da recomendação; o mantenedor pode trocar o texto.
- **A observação do "repetir" (A8)**: issue própria, por decisão do mantenedor de 22/12/2026 00:05; quem orquestra a abre.
- **Contradição no `docs/adr/README.md`**: a linha 16 manda atualizar o que o ADR cita e a linha 18 manda não reescrever o ADR substituído. Falta o texto que diz qual vale para o ADR já substituído (o caso do ADR 0018 foi resolvido pela decisão do mantenedor).
- **E2E**: o `backoffice-e2e/src/connections.spec.ts` mudou (as células da linha da conexão ganharam "60" e "Não se aplica") e só roda no lote final.
- **O minuto do cron do `engineering-metrics`**: issue pequena de CI, se os atrasos continuarem.
- **O rótulo "Carregar mais" na convenção do painel**: não há texto escrito; sugestão de uma linha no `AGENTS.md` do backoffice, a decidir.
- **Repetições que a issue não listou e a entrega não tratou**: o `WHY` de `packages/process-cel/build.gradle`, `CelExpressionEngine.java:37`, `FailureMessages.java:13` (todos citam o adaptador do painel), e `apps/backend/AGENTS.md:3` e a rule `services-bff` ("o BFF que cuida da sessão"); a linha 3 do `AGENTS.md` da raiz ainda diz que `board`, `process`, `run` e `task` têm "por ora só a rota mínima".
- **Fatos do cartão sem frase**: `card.step-delegated.v1`, `card.step-released.v1`, `card.step-ended.v1`, `card.run-released.v1` e `task.completion-requested.v1` seguem como "Mudança registrada.".
- **Blocos de comentário acima de 6 linhas que ficaram**: o de `write_delta_settings` em `tools/sonar/analyze-branch.sh`, os outros do `InterpreterWorkflow.java` (inclusive o javadoc de `closedView`) e `CardFact.java:6-12`.
- **Aviso de act do `PeopleScreen`**: `people-screen.spec.tsx` imprime "not wrapped in act" na rodada; não é desta entrega.
- **`skill-go`**: comentário no corpo de `main` (`SKILL.md:80-81`), código comentado (`:129`) e `references/erros-context-concorrencia.md:26`.
- **E2E**: rodar `connections.spec.ts` (mudou) e `access-admin.spec.ts` (criar espaço agora relê a sessão).
