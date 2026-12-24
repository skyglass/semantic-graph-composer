package net.skycomposer.semanticgraph.gateway.workspaces;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.util.concurrent.CountDownLatch;

/**
 * Starts the admin UI on the test world (Keycloak, PostgreSQL 18 with the token validator, the real gateway, a local
 * cluster) for a person to try it in a browser, and keeps them running until it is stopped (Ctrl+C). Keycloak names
 * itself {@code http://keycloak:8080}, so the launcher forwards {@code 127.0.0.1:8080} to Keycloak's mapped port, and
 * the browser needs the name {@code keycloak} for {@code 127.0.0.1} in {@code /etc/hosts}. Not part of any test run.
 */
public final class StudioDevLauncher {
    private static final int KEYCLOAK_PORT = 8080;
    private static final int STUDIO_PORT = 8081;

    private StudioDevLauncher() {
    }

    /**
     * @param arguments none
     * @throws Exception when a part of the world does not start
     */
    public static void main(final String[] arguments) throws Exception {
        if (!InetAddress.getByName("keycloak").isLoopbackAddress()) {
            throw new IllegalStateException("The name keycloak does not lead to 127.0.0.1; add the line "
                    + "'127.0.0.1 keycloak' to /etc/hosts and start again.");
        }
        final WorkspaceWorld world = WorkspaceWorld.get();
        final URI keycloak = URI.create(world.keycloak.server());
        final ServerSocket forwarder = forward(KEYCLOAK_PORT, keycloak.getHost(), keycloak.getPort());
        final String studio = AdminUiSteps.studio(STUDIO_PORT);
        final String[] people = {"ada@example.com", "bo@example.com"};
        final StringBuilder logins = new StringBuilder();
        for (final String person : people) {
            world.keycloak.signUp(person);
            logins.append("\n  ").append(person).append(" / ").append(world.keycloak.password(person));
        }
        final CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            AdminUiSteps.stopTheStudio();
            WorkspaceWorld.stopTheWorld();
            try {
                forwarder.close();
            } catch (final IOException exception) {
                // stopping anyway
            }
            stopped.countDown();
        }));
        System.out.println("\nThe admin UI runs at " + studio + "/ (Ctrl+C stops it and its world)."
                + "\nLog in with a generated password of this run only:" + logins + "\n");
        stopped.await();
    }

    private static ServerSocket forward(final int port, final String host, final int target) throws IOException {
        final ServerSocket server = new ServerSocket();
        try {
            server.bind(new InetSocketAddress("127.0.0.1", port));
        } catch (final IOException exception) {
            throw new IllegalStateException("Port " + port + " is taken; stop what uses it, since Keycloak names "
                    + "itself keycloak:" + port + ".", exception);
        }
        final Thread accepting = new Thread(() -> {
            while (!server.isClosed()) {
                try {
                    final Socket browser = server.accept();
                    final Socket keycloak = new Socket(host, target);
                    pipe(browser.getInputStream(), keycloak.getOutputStream(), keycloak);
                    pipe(keycloak.getInputStream(), browser.getOutputStream(), browser);
                } catch (final IOException exception) {
                    // the forwarder was closed, or one connection failed
                }
            }
        }, "keycloak-forwarder");
        accepting.setDaemon(true);
        accepting.start();
        return server;
    }

    private static void pipe(final InputStream from, final OutputStream to, final Socket closing) {
        final Thread copying = new Thread(() -> {
            try (closing) {
                from.transferTo(to);
            } catch (final IOException exception) {
                // the other side closed
            }
        }, "keycloak-forwarder-pipe");
        copying.setDaemon(true);
        copying.start();
    }
}
