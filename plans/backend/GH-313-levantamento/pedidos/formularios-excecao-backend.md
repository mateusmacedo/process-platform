# Pedido ao backend: conferência e exceção na resolução do incidente (passo D2 do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o `desenho-pacote-3.md` (3.3, 3, segurança, observabilidade e as questões Q4 e Q5), as entradas 38, 95 e 96 do `GH-313-relatorio-de-decisoes.md`, e os retornos `formularios-infra-1.md` (nomes exatos das variáveis), `formularios-grupo-1.md` (ponto de encaixe em `ProcessRun.requireFits`) e `formularios-lote-1.md` (contrato).

## Arquivos exclusivos

Código de produção e `openapi/` de `apps/backend/run/**` e `packages/run-persistence`; `apps/backend/access/**` só para a permissão nova; no `activity-worker`, `internal/machineauth`, `cmd/activity-worker` e o README, com os testes Go; no `backoffice-bff`, só se a rota do incidente não repassar o corpo. Nada de `src/test` de Java (outro agente os edita agora), `serverless.yml`, infraestrutura ou painel.

## O que entregar

1. **Worker Go**: aceitar dois clientes de máquina, o do `task` (`TASK_CLIENT_ID`) e o do `run` (`RUN_CLIENT_ID`), os dois exigidos na partida; a linha do lote diz qual serviço chamou, por nome fixo e nunca pelo id do cliente. Qualquer outro cliente segue recusado. Com testes, `go vet` e `go test` do serviço.
2. **Cliente de máquina na API do `run`**, no molde do `task` (`oidc-client`, `rest-client`, segredo do Secrets Manager, prazo de leitura de 8 s), com a porta de conferência no núcleo do `run` e o adaptador em `adapters/out/rest`. O que for igual ao do `task` e der para reusar sem um serviço importar o outro, reuse; senão, diga no retorno o que ficou repetido e por quê.
3. **Conferência ao resolver o incidente**, com as mesmas regras da decisão da tarefa: lote único, 50 valores distintos, `429` à parte, indisponível conforme a regra do campo. A chamada externa acontece antes da transação que grava. A repetição com a mesma chave devolve o primeiro resultado, sem conferir de novo.
4. **Exceção** (`override: {justification}`, de 10 a 500 caracteres), só com `executions:override-check` além de `executions:manage`: `403` sem a permissão; `400` quando não há campo barrado. Ela passa o recusado e o indisponível que barra, e nunca o obrigatório ausente, o tipo inválido ou o `429`.
5. **Registro**: `notChecked` e `override {justification, fields}` no fato e na persistência, opcionais; registro antigo é lido como vazio.
6. **Permissão nova no catálogo do `access`**, com nome e descrição em português, no precedente da `executions:migrate`. Confira como os papéis padrão são montados e diga no retorno quem a recebe num espaço novo e num que já existe. Por padrão, só a administração do espaço.
7. **Observabilidade**: a recusa e a exceção visíveis em log e medida, sem a justificativa, o valor nem a pessoa.

Java não se compila nem se testa aqui: confira cada importação por leitura, diga que não rodou e liste o que rodar, inclusive os locks da dependência nova. `go vet` e `go test` do `activity-worker` podem rodar.

Retorno: `../retornos/formularios-excecao-backend.md`, com as decisões e as opções, as assinaturas novas, o contrato para o painel e os casos a provar.
