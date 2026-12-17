package net.skycomposer.semanticgraph.processor.bdd.asynchronous;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.processor.ProcessorCompilation;

/** The build's glue of {@code idempotent-asynchronous-writer}: the aggregate compiled the way a client's build does. */
public class AsynchronousWritesSteps {
    private String source;
    private String name;
    private ProcessorCompilation.Result result;

    @Given("the aggregate {string} with asynchronous writes and no field annotated with {string}")
    public void withoutVersion(final String aggregate, final String annotation) {
        this.name = aggregate;
        this.source = "package com.example;\nimport net.skycomposer.semanticgraph.annotation.*;\n"
                + "@Aggregate @AsynchronousWrites public class " + aggregate + " {\n  @Identity String id;\n"
                + "  @Attribute java.math.BigDecimal amount;\n}\n";
        assertThat(this.source).doesNotContain(annotation);
    }

    // [at -> scn~persistence.idempotent-asynchronous-writer-refuses-an-asynchronous-aggregate-without-a-version~1]
    @When("the annotation processor compiles it")
    public void compile() {
        this.result = ProcessorCompilation.compile(Map.of("com.example." + this.name, this.source));
    }

    @Then("the build fails with {string} naming {string}")
    public void fails(final String code, final String aggregate) {
        assertThat(this.result.errors()).singleElement().asString().startsWith(code + ": ")
                .contains("com.example." + aggregate);
        assertThat(this.result.model()).isEmpty();
    }
}
