package net.skycomposer.moneytrail.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;

/** The build's steps of the local deployment's compose file, read as text. */
public class LocalDeploymentSteps {
    private List<String> compose;

    @Given("the local deployment")
    public void theLocalDeployment() throws IOException {
        this.compose = Files.readAllLines(Path.of("../deployment/compose.yml"));
    }

    // [at -> scn~use-money-trail-in-the-browser.publishes-money-trail-on-this-machine-only~1]
    @Then("Money Trail's port is published on {string} only")
    public void publishedOn(final String address) {
        // Every published port of the deployment, Traefik's in front of Money Trail and the gateway's readiness alike.
        final List<String> published = this.compose.stream().map(String::strip)
                .filter(line -> line.matches("- \"[^\"]*:\\d+:\\d+\"") || line.matches("- \"[^\"]*:[^\"]*:80\""))
                .toList();
        assertThat(published).isNotEmpty().allSatisfy(line -> assertThat(line).startsWith("- \"" + address + ":"));
    }
}
