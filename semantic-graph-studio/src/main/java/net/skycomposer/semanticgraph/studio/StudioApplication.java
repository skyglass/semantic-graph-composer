package net.skycomposer.semanticgraph.studio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** The workspace studio's backend: the admin UI and its JSON endpoints. */
@SpringBootApplication
@EnableConfigurationProperties(StudioSettings.class)
public class StudioApplication {
    /**
     * @param arguments the command line
     */
    public static void main(final String[] arguments) {
        SpringApplication.run(StudioApplication.class, arguments);
    }
}
