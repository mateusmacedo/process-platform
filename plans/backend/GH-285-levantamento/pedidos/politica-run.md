# Pacote 2, `run`: a política no despacho (#287, passo 2.4)

Leia `construcao-comum.md` (as restrições valem iguais), `contrato-politica-e-posse.md`, a issue #287, a seção 3 de `retornos/posse.md` e `retornos/construcao-run.md`. A leitura da política no grafo é escrita antes, por outro agente, em `packages/process-graph`: confira o que ele entregou e use sem mudar.

**Seus arquivos**: `apps/backend/run/**` (menos `scripts/`), `packages/run-persistence/**`, o esquema e os exemplos de `task.dispatched.v1` em `packages/contracts`.

1. **Contrato**: `agentPolicy` opcional no corpo, com um exemplo válido com política, um sem e os inválidos.
2. **Despacho**: a política da versão em que a tarefa está, na abertura, na retomada e na migração. Compensação, atividade avulsa e versão de semântica anterior saem sem o campo.
3. **Replay**: os históricos gravados continuam a passar; efeito gravado sem o campo é lido como sem política, com teste.
4. **Tamanho**: a mensagem com a política e o `processData` no limite continua abaixo do que a fila aceita, com teste do que acontece ao passar.
5. **Observabilidade** (a linha do despacho diz que há política, sem o conteúdo) e **documentação** (`README.md` do `run` e do `run/worker`).

Retorno em `retornos/politica-run.md`.
