# Pacote 2, painel: seção "Agente" na etapa e titular agente (#287, passo 2.6, e #288, passo 3.5)

Leia `construcao-comum.md` (as restrições valem iguais), `contrato-politica-e-posse.md`, `contrato-agentes.md`, as issues #287 e #288 e as seções 3.4 e 4.3 de `retornos/posse.md`. Os serviços são escritos ao mesmo tempo por outros agentes: siga o contrato, e não o código deles.

**Seus arquivos**: em `apps/frontend/backoffice/src`, `processos/properties`, `processos/model`, `processos/tarefas`, `shared/process`, `shared/api/task-*`, `quadro/task-facts*`, com os testes; em `apps/frontend/backoffice-e2e`, os simulados de `task` e `process` e os testes. **Fora**: `processos/description` e `quadro/details/path-explanation*`, que a sessão jarvis edita. Se precisar deles, diga no retorno.

1. **O desenho guarda a política**: `draft-fields.ts` e `conversion.ts` conhecem o campo. Teste de que abrir, editar outra coisa e salvar não a perde: hoje campo desconhecido cai sem aviso.
2. **Seção "Agente"** nas propriedades da tarefa humana: agente, modo, ligação de cada dado do perfil a um campo (só os que servem), ações e equipe de retorno (só os candidatos fixos da etapa). Erros da validação ao lado do campo.
3. **Estados**: chave desligada (com e sem política), sem agente ativo, agente suspenso ou com perfil trocado, somente leitura para quem não tem `processes:update`, carregando e erro com nova tentativa.
4. **Titular agente**: "Em análise por <nome> · IA" na caixa, nas etapas pendentes e no cartão; ações por `allowedActions`; o agente no histórico; `409 task_held_by_agent` com aviso próprio.
5. **Acessibilidade**: rótulo, teclado, foco no primeiro erro e anúncio. O indicador "IA" é texto.
6. **Testes**: unidade de cada estado e e2e contra o OpenAPI.

Retorno em `retornos/politica-painel.md`.
