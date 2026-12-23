package net.skycomposer.semanticgraph.test.gateway;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.images.builder.ImageFromDockerfile;

import com.github.dockerjava.api.exception.NotFoundException;

import net.skycomposer.sgc.testsupport.BuildLock;

/**
 * The test database of token logins: the Apache AGE image with PostgreSQL 18's token validator, built once per machine
 * and tagged by the hash of its Dockerfile, so a changed Dockerfile builds a new image.
 */
final class AgeWithTokenValidatorImage {
    private static final String DOCKERFILE = "net/skycomposer/semanticgraph/test/gateway/age-with-token-validator/"
            + "Dockerfile";

    private AgeWithTokenValidatorImage() {
    }

    /** @return the image's name, built first when this machine does not have it */
    static synchronized String name() {
        final String name = "localhost/semantic-graph-age-with-token-validator:" + hash();
        BuildLock.whileHolding(Path.of(System.getProperty("java.io.tmpdir"), "semantic-graph-age-image.lock"), () -> {
            try {
                DockerClientFactory.instance().client().inspectImageCmd(name).exec();
            } catch (final NotFoundException missing) {
                new ImageFromDockerfile(name, false).withFileFromClasspath("Dockerfile", DOCKERFILE).get();
            }
        });
        return name;
    }

    private static String hash() {
        try (InputStream dockerfile = AgeWithTokenValidatorImage.class.getClassLoader().getResourceAsStream(
                DOCKERFILE)) {
            if (dockerfile == null) {
                throw new IllegalStateException(DOCKERFILE + " is missing from the test kit.");
            }
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(dockerfile.readAllBytes()))
                    .substring(0, 12);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
