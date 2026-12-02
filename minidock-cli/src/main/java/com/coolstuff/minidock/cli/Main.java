package com.coolstuff.minidock.cli;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * Usage:
 *   run [--cpu MICROS] [--mem BYTES] ID ROOTFS -- CMD [ARGS...]
 *   ps | stop ID | rm ID | logs ID
 * API base URL comes from MINIDOCK_URL (default http://localhost:8080).
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length == 0) {
            return usage();
        }
        String url = System.getenv().getOrDefault("MINIDOCK_URL", "http://localhost:8080");
        MinidockClient client = new MinidockClient(URI.create(url));
        try {
            switch (args[0]) {
                case "run" -> {
                    return doRun(client, args);
                }
                case "ps" -> {
                    System.out.printf("%-20s %-10s %s%n", "ID", "STATUS", "PID");
                    for (ContainerResponse c : client.list()) {
                        System.out.printf("%-20s %-10s %d%n", c.id(), c.status(), c.pid());
                    }
                }
                case "stop" -> System.out.println(client.stop(requireId(args)).status());
                case "rm" -> client.remove(requireId(args));
                case "logs" -> System.out.print(client.logs(requireId(args)));
                default -> {
                    return usage();
                }
            }
            return 0;
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            return usage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 130;
        } catch (java.io.IOException e) {
            System.err.println("error: " + e.getMessage());
            return 1;
        }
    }

    private static int doRun(MinidockClient client, String[] args) throws java.io.IOException, InterruptedException {
        Long cpu = null;
        Long mem = null;
        List<String> positional = new ArrayList<>();
        List<String> command = new ArrayList<>();
        int i = 1;
        for (; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--")) {
                i++;
                break;
            }
            switch (a) {
                case "--cpu", "--mem" -> {
                    if (i + 1 >= args.length) {
                        System.err.println(a + " requires a value");
                        return usage();
                    }
                    long v;
                    try {
                        v = Long.parseLong(args[++i]);
                    } catch (NumberFormatException e) {
                        System.err.println(a + " requires a numeric value");
                        return usage();
                    }
                    if (a.equals("--cpu")) {
                        cpu = v;
                    } else {
                        mem = v;
                    }
                }
                default -> positional.add(a);
            }
        }
        for (; i < args.length; i++) {
            command.add(args[i]);
        }
        if (positional.size() != 2 || command.isEmpty()) {
            return usage();
        }
        client.create(positional.get(0), command, positional.get(1), cpu, mem);
        ContainerResponse started = client.start(positional.get(0));
        System.out.println(started.id() + " " + started.status());
        return 0;
    }

    private static String requireId(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("expected exactly one container id");
        }
        return args[1];
    }

    private static int usage() {
        System.err.println("usage: minidock run [--cpu MICROS] [--mem BYTES] ID ROOTFS -- CMD [ARGS...]\n"
                + "       minidock ps | stop ID | rm ID | logs ID");
        return 2;
    }
}
