package io.worxbend.lodeember.desktop;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Takes one order per line on a Unix socket and answers each with one line. Only the user who started the game can reach
 * it: the socket is a file, made with that user's rights, and nothing listens on the network.
 */
final class ControlServer implements AutoCloseable {
    record Order(String line, CompletableFuture<String> answer) {}

    private final Path path;
    private final ServerSocketChannel server;
    private final LinkedBlockingQueue<Order> orders = new LinkedBlockingQueue<>();

    ControlServer(Path path) {
        this.path = path;
        try {
            Files.deleteIfExists(path);
            server = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
            server.bind(UnixDomainSocketAddress.of(path));
            Files.setPosixFilePermissions(path, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot listen on " + path, e);
        }
        Thread.ofPlatform().daemon().name("control").start(this::serve);
    }

    /** The next order, or null if none comes in time. */
    Order next(long millis) {
        try {
            return orders.poll(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void serve() {
        while (server.isOpen()) {
            try (SocketChannel client = server.accept();
                    BufferedReader in = new BufferedReader(Channels.newReader(client, StandardCharsets.UTF_8));
                    Writer out = Channels.newWriter(client, StandardCharsets.UTF_8)) {
                for (String line = in.readLine(); line != null; line = in.readLine()) {
                    Order order = new Order(line, new CompletableFuture<>());
                    orders.add(order);
                    out.write(order.answer().join() + "\n");
                    out.flush();
                }
            } catch (IOException e) {
                // The client went away; the next one may connect.
            }
        }
    }

    @Override
    public void close() {
        try {
            server.close();
            Files.deleteIfExists(path);
        } catch (IOException e) {
            System.err.println("Could not remove " + path + ": " + e.getMessage());
        }
    }
}
