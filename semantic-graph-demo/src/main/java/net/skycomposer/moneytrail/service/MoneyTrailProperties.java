package net.skycomposer.moneytrail.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The settings of Money Trail's service, {@code money-trail.*}.
 *
 * @param release the release of Money Trail this instance runs, such as {@code 2}: the released semantic model it
 *                writes and asks with, and the last migration it applies
 */
@ConfigurationProperties("money-trail")
public record MoneyTrailProperties(String release) {
    /** Applies the default: the newest release. */
    public MoneyTrailProperties {
        release = release == null || release.isBlank() ? MoneyTrailRelease.NEWEST : release;
    }
}
