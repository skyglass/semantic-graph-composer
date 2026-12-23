package net.skycomposer.semanticgraph.spring.bdd.nextstep;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.Optional;

import org.springframework.dao.DataAccessResourceFailureException;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.NextStep;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/** The steps of {@code next-step-adviser}: an error as the caller catches it, and the next step it carries. */
public class NextStepSteps {
    private Throwable failure;
    private Optional<NextStep> next;

    @Given("a save refused with {string}")
    @Given("a start refused with {string}")
    @Given("a read refused with {string}")
    @Given("a build refused with {string}")
    public void refusedWith(final String code) {
        this.failure = new SemanticGraphException(ErrorMessage.of(code, "A refusal of the scenario.", "None."));
    }

    @Given("a database error with SQLSTATE {string} inside a Spring data access exception")
    public void databaseError(final String sqlState) {
        this.failure = new DataAccessResourceFailureException("The statement failed.",
                new SQLException("The database refused the statement.", sqlState));
    }

    // [at -> scn~persistence.next-step-adviser-finds-again-after-another-instance-changed-the-aggregate~1]
    // [at -> scn~persistence.next-step-adviser-finds-again-when-the-outcome-is-unknown~1]
    // [at -> scn~persistence.next-step-adviser-finds-again-after-the-version-guard-refused-a-stale-save~1]
    // [at -> scn~persistence.next-step-adviser-finds-again-after-a-dropped-connection~1]
    // [at -> scn~persistence.next-step-adviser-fixes-the-input-for-a-value-outside-an-enumeration~1]
    // [at -> scn~persistence.next-step-adviser-fixes-the-deployment-for-a-table-without-its-version-guard~1]
    // [at -> scn~persistence.next-step-adviser-retries-reading-the-outcome-of-a-transaction~1]
    // [at -> scn~persistence.next-step-adviser-gives-no-next-step-for-a-build-error~1]
    @When("the caller asks for its next step")
    public void asks() {
        this.next = NextStep.of(this.failure);
    }

    @Then("the next step is {string}")
    public void nextStep(final String step) {
        assertThat(this.next).contains(NextStep.valueOf(step));
    }

    @Then("there is no next step")
    public void none() {
        assertThat(this.next).isEmpty();
    }
}
