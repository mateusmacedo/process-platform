# Pedido P7: adaptadores da OpenAI e da Anthropic (#277, backend)

Leia inteiros: `regras-comuns.md` (desta pasta), `../desenho-adaptadores.md`, `../retornos/adaptadores-p5-backend.md`, `../retornos/adaptadores-p6-qa.md`, os testes de `packages/inference-langchain4j/src/test` e as rules de `apps/backend/.agents/rules`.

## Entregar

- `packages/inference-langchain4j/{src/main/**,README.md}` até os testes do qa passarem. Nenhum `#277` pode sobrar em `UnsupportedOperationException`.
- Resposta 3xx do fornecedor: não seguir, e terminar como `MISCONFIGURED` (o endereço está errado, e repetir não resolve).
- `include(List.of("reasoning.encrypted_content"))` na OpenAI.
- Conferência em jar (`javap`) de cada método da biblioteca que usar; o que não conferiu, diga.
- Uma linha `WARN` por falha do fornecedor, com o fornecedor e o estado, sem chave, sem corpo do pedido e sem a resposta.

## Regras

- Não mude teste. Teste que lhe pareça errado vai no retorno, com o motivo.
- Nada de Gradle, `nx`, `javac`, JUnit, commit, `git add` ou subagente. Nenhuma chamada a fornecedor de verdade.
- Retorno em `../retornos/adaptadores-p7-backend.md`, gravado antes de encerrar.
