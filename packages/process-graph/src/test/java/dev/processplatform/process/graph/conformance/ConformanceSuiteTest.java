package dev.processplatform.process.graph.conformance;

import java.io.IOException;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

class ConformanceSuiteTest {

  @TestFactory
  Stream<DynamicTest> everyCaseHoldsInTheInterpreter() {
    return ConformanceCases.all().stream()
        .map(one -> DynamicTest.dynamicTest(one.displayName(), one.body()));
  }

  // NOTE: o relatório conta os casos registrados, passem ou não; quem
  // reprova é o teste dinâmico de cada caso.
  @AfterAll
  static void writeTheCoverageReport() throws IOException {
    CoverageReport.write(SpecRequirement.index(), ConformanceCases.all(),
        ConformanceCases.withoutCase());
  }
}
