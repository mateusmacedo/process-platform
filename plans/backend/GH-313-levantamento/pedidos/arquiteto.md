# Pedido ao arquiteto: desenho do pacote 1 (#322 e #334)

Objetivo: o desenho que permite a backend, qa e devops trabalharem sem dividir arquivo e sem adivinhar contrato. Não escreva código. Conferir tudo na worktree, que está em dia com a `main` de 29/12/2026 (`422b77dbe`); a evidência do plano é de `dd53f8073` e pode ter mudado.

Entregar `plans/backend/GH-313-levantamento/desenho-pacote-1.md`, com:

1. **Espaço excluído no `integration` e no `board`**: como o `run` consome `workspace.deleted.v1` (referência a copiar), o contrato do evento, a tabela e as chaves tocadas, a idempotência, a ordem fora de sequência e a conferência no momento do efeito (entrada externa, webhook, agenda, cartão por evento). Dizer como o serviço sabe que o espaço foi excluído no intervalo até o evento chegar, comparando ao menos duas opções. Regra do repositório: entre serviços, consulta de leitura pode, operação só por mensagem.
2. **`process`, `task`, `run` e `activity-worker`**: guardam algo que dispara sozinho? Resposta com a fonte.
3. **Checagem da esteira (1.5)**: o que ela lê para saber que um serviço tem efeito próprio e que consome a exclusão, onde mora e como prova um caso ruim. Lembrar que o `assistance` (#276) nascerá com consumidor de fila.
4. **Trace (1.6)**: a fonte única da lista, o formato, como Java, Go e o coletor a leem, onde a limpeza entra na exportação de cada um (conferir a API da versão usada do OpenTelemetry e do Quarkus no Context7 ou no código da dependência) e como a divergência reprova.
5. **Observabilidade (1.7)**: nome, dimensões e nível de cada log e medida, no padrão do vizinho, com a fonte.
6. **Contratos entre os papéis**: assinaturas das portas e dos casos de uso, nomes de fila, rota, variável e parâmetro.
7. **Divisão do trabalho por passo, de 1.1 a 1.7**: para cada passo, o papel, a lista exclusiva de arquivos, a ordem, o que pode ir em paralelo e a validação. O qa escreve primeiro os testes que falham (1.1), sem deixar o módulo sem compilar.
8. **Dúvidas que só o mantenedor resolve**, se houver, com opções e recomendação. Lista vazia é resposta válida.
