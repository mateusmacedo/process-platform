# Pedido ao agente `tela`: as telas de entrar, nova senha e recuperar senha

## Objetivo

A pessoa entra no painel, recupera a senha e troca a senha temporária por telas do próprio painel, em português e no visual dele. Hoje `/entrar` só tem um link para a página do provedor. Issues: #263, #264 e #265 (`gh issue view <n> -R mateusmacedo/process-platform`); os critérios de aceite delas valem como lista de conferência.

## Onde

Worktree `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-263`, branch `feat/GH-263-panel-sign-in`. Use caminhos absolutos. Não faça commit, push nem `git stash`.

**Arquivos seus, e só estes**: `apps/frontend/backoffice/src/app/entrar/**`, `apps/frontend/backoffice/src/core/session/session-routes*`, `apps/frontend/backoffice/src/shared/api/**` (só o que for de entrar e senha), `apps/frontend/backoffice/src/app/(painel)/perfil/**`, `apps/frontend/backoffice/src/scss/**` se precisar, `apps/frontend/backoffice/README.md` e `AGENTS.md`, e `apps/frontend/backoffice-e2e/**`. O resto é de outra pessoa, que trabalha ao mesmo tempo em `apps/backend`, `infra`, `docs`, `plans` e `.agents`.

Outra sessão vai mudar em `sign-in-card.tsx` só a forma de ler o `appConfig` (o nome do app): mantenha essa leitura num ponto só do arquivo.

## Leia antes

`AGENTS.md` da raiz, de `apps/frontend`, do `backoffice` e do `backoffice-e2e`; as rules `login-required`, `testing-conventions`, `typescript`, `error-handling` e `nextjs-16`; as skills `skill-react-best-practices` e `skill-react-component-structure`. O contrato é `apps/backend/backoffice-bff/openapi/openapi.yaml` (caminhos `/auth/sign-in*` e `/auth/password-reset*`): não o altere; se faltar algo nele, diga no retorno.

## O que construir

1. **`/entrar`**: ao abrir, lê `GET /auth/sign-in`.
   - `mode: panel`: formulário com usuário (nome da conta ou e-mail), senha, botão de mostrar a senha, "Esqueci a senha" e "Entrar", com estado de envio. Em `signed_in`, navega com carga completa da página para o `returnTo` da resposta, passado antes por `panelPathOrHome`. Em `new_password_required`, vai para `/entrar/nova-senha` com o `returnTo`.
   - `mode: provider`: a tela de hoje, com o link para `/auth/login`, sem mudança. É a volta atrás por configuração.
   - Falha ao ler as opções: mensagem e "Tentar de novo".
   - As mensagens de `?erro=` continuam.
2. **`/entrar/nova-senha`**: senha nova e repetição, com a regra da senha escrita e marcada item a item enquanto a pessoa digita. Conclui com `POST /auth/sign-in/new-password` e entra. `password_step_expired` leva a pessoa a saber o que fazer: entrar de novo com a senha temporária.
3. **`/entrar/recuperar-senha`**: primeiro o usuário (`POST /auth/password-reset/code`), depois o código, a senha nova e a repetição (`POST /auth/password-reset`), com reenviar o código e voltar ao login. O texto depois do pedido não diz se a conta existe. Ao concluir, avisa que a senha mudou e que as outras sessões foram encerradas, e leva a `/entrar`. Com `mode: provider`, a tela diz que a senha é cuidada na página do provedor e mostra o link.
4. **Perfil, seção "Senha"**: leva a `/entrar/recuperar-senha`. O texto deixa de falar em página do provedor.
5. **Erros**: cada `code` do contrato tem texto próprio do painel, em português, dizendo o que fazer; a mensagem de `password_rule_not_met` vem do servidor. `invalid_credentials` não diz qual dos dois está errado. O que foi digitado continua na tela, menos a senha. Rede fora do ar e resposta fora do formato têm mensagem.
6. **Acesso**: rótulos ligados aos campos, `autocomplete` certo (`username`, `current-password`, `new-password`, `one-time-code`), erro anunciado por leitor de tela e foco levado ao erro ou ao primeiro campo do passo, tudo por teclado, temas claro e escuro, sem depender só de cor. Uma `h1` por tela e título de página.
7. **Segredo**: usuário, senha e código nunca vão para endereço, `localStorage`, `console` nem para o relato de erro do navegador (`client-events`). Prove com teste.

## Testes

- Unidade ao lado do código, por papel e rótulo. Cobertura de linhas e ramos do código novo acima de 90% (o Sonar cobra).
- E2E: simulação das rotas novas em `src/support`, conferida contra o OpenAPI do BFF como as outras, e specs do caminho certo e dos erros das três telas, do modo `provider`, do teclado e de que nenhuma tela do painel abre antes da troca da senha temporária. Os specs que já existem de `/entrar` continuam valendo no que não mudou; diga no retorno cada um que precisou mudar e por quê.
- Atualize os `AGENTS.md` e o `README.md` do painel e do e2e no que descrevem o login.

## Regras de código

- Comentário só acima da declaração, nunca no corpo, e só para o porquê (`WHY:` ou `NOTE:`). Nada de citar plano ou issue no código.
- Só CoreUI Free, sem dependência nova. Sem `any`. Tipos com nome. Arquivo de até ~300 linhas, função de até ~80.
- Reuse o que existe em `shared/ui`, `shared/hooks` e `shared/api` antes de criar.
- Exclusão só com `trash`. Comandos no zsh: padrões e endereços com `?` ou `*` entre aspas.

## Validação

- Durante o trabalho, só o leve: um arquivo do Vitest por vez, por `~/.claude/bin/heavy-run`, e `pnpm exec biome check <arquivos>`.
- No fim, uma vez cada, com a trava comum: `NX_DAEMON=false GRADLE_OPTS=-Dorg.gradle.daemon=false flock /tmp/claude-1000/process-platform-validation.lock ~/.claude/bin/heavy-run 'pnpm nx typecheck backoffice'` e o mesmo com `backoffice-e2e`. Não rode e2e, build nem a suíte inteira: a esteira roda.
- Não suba nem pare nada no Floci.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `/home/mateus/work/Projects/estudos/playground/.claude/worktrees/GH-263/plans/backend/GH-262-levantamento/retornos/tela.md`: o que ficou pronto por critério de aceite, os arquivos por projeto, cada decisão com opções, escolhida e porquê, o que não foi testado e o que falta no contrato. Na mensagem final, só um resumo de até 40 linhas com o caminho do arquivo.
