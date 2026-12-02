package com.coolstuff.minidock.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NamespaceLauncherLaunchTest {

    @TempDir
    Path dir;

    @Test
    void launchRedirectsOutputToLogFile() throws Exception {
        Path logFile = dir.resolve("out.log");
        Process process = new NamespaceLauncher().launch(List.of("/bin/echo", "hi"), logFile);
        process.waitFor(5, TimeUnit.SECONDS);
        assertTrue(Files.readString(logFile).contains("hi"));
    }

    @Test
    void launchRedirectsStderrToLogFile() throws Exception {
        Path logFile = dir.resolve("err.log");
        Process process = new NamespaceLauncher().launch(List.of("/bin/sh", "-c", "echo oops 1>&2"), logFile);
        process.waitFor(5, TimeUnit.SECONDS);
        assertTrue(Files.readString(logFile).contains("oops"));
    }

    @Test
    void launchAppendsRatherThanTruncates() throws Exception {
        Path logFile = dir.resolve("append.log");
        Files.writeString(logFile, "first\n");
        Process process = new NamespaceLauncher().launch(List.of("/bin/echo", "second"), logFile);
        process.waitFor(5, TimeUnit.SECONDS);
        assertEquals("first\nsecond\n", Files.readString(logFile));
    }

    // Plan's second test launched the real unshare argv; that needs Linux + root, which unit tests
    // must not. We check only that buildCommand output is what launch() would be handed.
    @Test
    void buildCommandOutputIsAWellFormedLaunchArgument() {
        ContainerSpec spec = new ContainerSpec("c1", List.of("/bin/echo", "hi"), dir,
                OptionalLong.empty(), OptionalLong.empty());
        List<String> argv = NamespaceLauncher.buildCommand(spec);
        assertEquals("unshare", argv.get(0));
        assertEquals(List.of("chroot", dir.toString(), "/bin/echo", "hi"), argv.subList(argv.size() - 4, argv.size()));
    }
}
