package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Collectors;

import org.eclipse.microprofile.config.Config;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.assistance.consumer.adapters.out.inference.SecretsManagerProviderKeys;
import dev.processplatform.assistance.consumer.config.EvaluationWiring;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.config.SmallRyeConfigBuilder;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;

/**
 * Roda os casos nos modelos dos fornecedores e mede. Gasta dinheiro: tem a tag
 * paid, fica fora do test e só roda pelo evaluateModels.
 *
 * <p>
 * NOTE: caso reprovado não falha a tarefa, porque é a medida. Ela falha quando a
 * rodada é interrompida.
 */
@Tag("paid")
class ModelEvaluation {

  private static final String PREFIX = "processplatform.assistance.";

  @Test
  void measuresTheSelectedCasesOnTheSelectedModels() {
    assertEquals("paid", System.getenv("ASSISTANCE_EVALUATION"),
        "a avaliação gasta dinheiro e pede ASSISTANCE_EVALUATION=paid");
    Config config = configuration();
    assertEquals("providers",
        config.getValue(PREFIX + "inference", String.class));
    EvaluationSelection selection = EvaluationSelection.of(System.getenv(),
        EvaluationCases.all(), models(config));
    Path output = Path.of(System.getProperty("assistance.evaluation.output"),
        String.valueOf(System.currentTimeMillis()));
    EvaluationReport report = new EvaluationReport();
    String stopped;
    try (
        SpendLedger ledger = SpendLedger.open(Path
            .of(System.getProperty("assistance.evaluation.ledger")));
        SecretsManagerAsyncClient secrets = FlociSecrets
            .client(System.getenv("AWS_ENDPOINT_URL"))) {
      TurnInference inference = EvaluationWiring.inference(config,
          provider -> new SecretsManagerProviderKeys(secrets, provider,
              config.getValue(PREFIX + provider.value() + ".secret-arn",
                  String.class),
              Clock.systemUTC()));
      try {
        stopped = new Round(selection, inference, ledger, output, report)
            .run();
      } finally {
        System.out.println(report.table(ledger.totalMicros()));
        System.out.println("Respostas em " + output);
      }
    }
    assertNull(stopped);
  }

  private static Config configuration() {
    Properties defaults = new Properties();
    try (InputStream file = ModelEvaluation.class
        .getResourceAsStream("/evaluation/models.properties")) {
      defaults.load(file);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
    return new SmallRyeConfigBuilder().addDefaultSources()
        .withDefaultValues(defaults.stringPropertyNames().stream()
            .collect(Collectors.toMap(name -> name,
                name -> defaults.getProperty(name))))
        .build();
  }

  private static Map<InferenceProvider, String> models(Config config) {
    Map<InferenceProvider, String> models = new EnumMap<>(
        InferenceProvider.class);
    for (InferenceProvider provider : InferenceProvider.values()) {
      models.put(provider, config
          .getValue(PREFIX + provider.value() + ".model", String.class));
    }
    return models;
  }

  private record Round(EvaluationSelection selection, TurnInference inference,
      SpendLedger ledger, Path output, EvaluationReport report) {

    /**
     * Uma repetição roda nos modelos todos antes da seguinte. Devolve o motivo
     * da interrupção, ou nulo quando tudo o que foi pedido rodou.
     */
    String run() {
      Map<String, String> stopped = new LinkedHashMap<>();
      for (int repetition = 1; repetition <= selection
          .repetitions(); repetition++) {
        for (EvaluationSelection.Model model : selection.models()) {
          if (!stopped.containsKey(model.name())) {
            runCases(model, repetition)
                .ifPresent(reason -> stopped.put(model.name(), reason));
          }
        }
      }
      return stopped.isEmpty() ? null : String.join("; ", stopped.values());
    }

    private Optional<String> runCases(EvaluationSelection.Model model,
        int repetition) {
      for (EvaluationCase evaluated : selection.cases()) {
        Optional<String> stopped = runOne(model, evaluated, repetition);
        if (stopped.isPresent()) {
          return stopped;
        }
      }
      return Optional.empty();
    }

    private Optional<String> runOne(EvaluationSelection.Model model,
        EvaluationCase evaluated, int repetition) {
      LedgerReservations reservations = new LedgerReservations(ledger,
          model.name(), evaluated.id());
      long started = System.nanoTime();
      EvaluationRun.Answer answer = answer(model, evaluated, reservations);
      long millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
      keep(model, evaluated, repetition, answer.outcome());
      Optional<String> stopped = reservations.stopReason();
      if (stopped.isPresent()) {
        return Optional
            .of(stopped.get() + " (" + answer.outcome().status() + ")");
      }
      List<String> failures = EvaluationCheck.failures(evaluated,
          answer.outcome());
      report.add(new EvaluationReport.Line(model.name(), evaluated.id(),
          repetition, failures, millis, answer.usage().inputTokens(),
          answer.usage().outputTokens(), answer.usage().costMicros()));
      return Optional.empty();
    }

    private EvaluationRun.Answer answer(EvaluationSelection.Model model,
        EvaluationCase evaluated, LedgerReservations reservations) {
      try {
        return EvaluationRun.answer(evaluated, model.provider(), inference,
            reservations, EvaluationWiring.limits());
      } catch (SpendRefused refused) {
        throw refused;
      } catch (RuntimeException broken) {
        return new EvaluationRun.Answer(
            EvaluationOutcome
                .without("erro_" + broken.getClass().getSimpleName()),
            0, InferenceUsage.NONE);
      }
    }

    private void keep(EvaluationSelection.Model model,
        EvaluationCase evaluated, int repetition, EvaluationOutcome outcome) {
      Path file = output.resolve(model.name()).resolve(
          evaluated.id().replace('/', '_') + "-" + repetition + ".json");
      try {
        Files.createDirectories(file.getParent());
        new ObjectMapper().writerWithDefaultPrettyPrinter()
            .writeValue(file.toFile(), outcome);
      } catch (IOException failed) {
        throw new UncheckedIOException(failed);
      }
    }
  }
}
