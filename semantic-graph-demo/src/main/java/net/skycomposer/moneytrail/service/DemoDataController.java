package net.skycomposer.moneytrail.service;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The demo's data tools, there only when the deployment turned them on ({@code money-trail.demo-data=true}): clean up
 * deletes every account and transfer, rebuild cleans up and writes the sample data again. Both are writes a page of
 * another site cannot send: the browser asks the service before a {@code DELETE} or a JSON {@code POST}, and the
 * service allows no other site.
 */
@RestController
public class DemoDataController {
    private final Bank bank;
    private final boolean enabled;

    /**
     * @param bank       the bank
     * @param properties the service's settings, whose {@code demoData} turns the tools on
     */
    public DemoDataController(final Bank bank, final MoneyTrailProperties properties) {
        this.bank = bank;
        this.enabled = properties.demoData();
    }

    /** @return whether this instance offers the data tools, so the page shows or hides them */
    @GetMapping("/demo-data")
    public Map<String, Object> state() {
        return Map.of("enabled", this.enabled);
    }

    /** @return how many rows the clean-up deleted */
    @DeleteMapping("/demo-data")
    public Map<String, Object> cleanUp() {
        turnedOn();
        return Map.of("removed", this.bank.cleanUp());
    }

    /** @return what the rebuild did: rows deleted, accounts opened, transfers booked */
    @PostMapping(path = "/demo-data", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> rebuild() {
        turnedOn();
        return this.bank.rebuild();
    }

    private void turnedOn() {
        if (!this.enabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This instance offers no data tools; the"
                    + " deployment turns them on with money-trail.demo-data=true.");
        }
    }
}
