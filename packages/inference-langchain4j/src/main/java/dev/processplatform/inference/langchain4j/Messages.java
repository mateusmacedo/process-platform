package dev.processplatform.inference.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Traduz o pedido e o histórico para as mensagens da biblioteca. */
final class Messages {

  private Messages() {
  }

  /** Instruções, entrada e, por volta passada, a resposta e os resultados. */
  static List<ChatMessage> of(TurnRequest request) {
    List<ChatMessage> messages = new ArrayList<>();
    messages.add(SystemMessage.from(request.instructions()));
    messages.add(UserMessage.from(Json.write(request.input())));
    for (PastTurn turn : request.history()) {
      addPastTurn(messages, turn);
    }
    return messages;
  }

  static ChatRequest request(TurnRequest request, boolean strictTools) {
    return ChatRequest.builder()
        .messages(of(request))
        .toolSpecifications(
            ToolSchemas.specifications(request.tools(), strictTools))
        .maxOutputTokens(request.maxOutputTokens())
        .build();
  }

  // WHY: a continuação é a resposta como veio, com o raciocínio; sem ela, a
  // mensagem é reconstruída só com as chamadas.
  private static void addPastTurn(List<ChatMessage> messages, PastTurn turn) {
    if (turn.continuation() instanceof LangChain4jContinuation continuation) {
      messages.add(continuation.message());
    } else if (!turn.exchanges().isEmpty()) {
      messages.add(rebuilt(turn.exchanges()));
    }
    for (ToolExchange exchange : turn.exchanges()) {
      messages.add(result(exchange));
    }
  }

  private static AiMessage rebuilt(List<ToolExchange> exchanges) {
    return AiMessage.builder()
        .toolExecutionRequests(exchanges.stream().map(Messages::call).toList())
        .build();
  }

  private static ToolExecutionRequest call(ToolExchange exchange) {
    return ToolExecutionRequest.builder()
        .id(exchange.call().callId())
        .name(exchange.call().name())
        .arguments(Json.write(exchange.call().arguments()))
        .build();
  }

  // WHY: o modelo lê a recusa pela chave refused; o valor da porta a guarda com
  // outro nome.
  private static Map<String, Object> content(ToolResult result) {
    return result.refused()
        ? Map.of("refused", result.refusalCode())
        : result.value();
  }

  private static ToolExecutionResultMessage result(ToolExchange exchange) {
    return ToolExecutionResultMessage.builder()
        .id(exchange.call().callId())
        .toolName(exchange.call().name())
        .text(Json.write(content(exchange.result())))
        .isError(exchange.result().refused())
        .build();
  }
}
