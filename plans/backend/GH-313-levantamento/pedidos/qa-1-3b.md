# Pedido ao qa: gravação que respeita o encerramento, e a origem do evento (#322)

Valem as `regras-comuns.md`. Leia `pedidos/backend-1-3b.md`, `retornos/backend-1-3b.md` e `retornos/qa-1-3.md` inteiros.

1. Os seis itens da seção "Testes que faltam" do `retornos/backend-1-3b.md`. O código veio antes do teste. Por isso, para cada proteção, diga no retorno a **sabotagem** que prova o teste: arquivo, linha, o que trocar e qual teste tem de falhar. Quem orquestra roda a sabotagem e a desfaz.
2. As fakes em memória (`InMemory*`) passam a recusar a gravação depois da marca, como a persistência real.
3. **Vermelho, antes do código**: nos três consumidores (`integration`, `board` e `run-worker`), cada exemplo de `packages/contracts/examples/workspace.deleted.v1/invalid` é recusado sem efeito nenhum: sem marca, sem desligar nada, sem apagar credencial, sem cancelar execução. O contrato já recusa `other-origin` e `version-zero`; o `integration` hoje os aceitaria. Escreva um teste por exemplo, percorrendo a pasta, e diga quais falham hoje em cada consumidor. O evento apaga credencial e cancela execução: mensagem fora do contrato não pode chegar a esse efeito.
4. `run-worker`: espere a linha `codigo` no fim de `tmp/time/run-testes.log` antes de editar testes de `apps/backend/run`. O `qa-334` edita `packages/tracing`, `packages/go-tracing`, os testes Go e, depois, um teste novo de ligação por aplicação: não toque nos arquivos dele, e não altere os `FlociProfile`.

Retorno: `retornos/qa-1-3b.md`.
