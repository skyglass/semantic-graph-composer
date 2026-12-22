package net.skycomposer.moneytrail.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of Money Trail's service, {@code money-trail.*}.
 *
 * @param release  the release of Money Trail this instance runs, such as {@code 2}: the released semantic model it
 *                 writes and asks with, and the last migration it applies
 * @param demoData whether the service offers to clean up and rebuild its sample data ({@code money-trail.demo-data},
 *                 off unless a deployment turns it on): it deletes every account and transfer, so only a demo
 *                 deployment turns it on
 */
@ConfigurationProperties("money-trail")
public record MoneyTrailProperties(String release, boolean demoData) {
    /** Applies the default: the newest release. */
    public MoneyTrailProperties {
        release = release == null || release.isBlank() ? MoneyTrailRelease.NEWEST : release;
    }
}
