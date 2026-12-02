package com.coolstuff.minidock.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Builds the unshare + chroot argv for a container and launches processes with log capture. */
public class NamespaceLauncher implements ProcessLauncher {

    private static final List<String> NAMESPACE_FLAGS = List.of(
            "unshare", "--mount", "--uts", "--ipc", "--pid", "--net", "--fork", "--mount-proc");

    public static List<String> buildCommand(ContainerSpec spec) {
        List<String> argv = new ArrayList<>(NAMESPACE_FLAGS);
        argv.add("chroot");
        argv.add(spec.rootfs().toString());
        argv.addAll(spec.command());
        return List.copyOf(argv);
    }

    /** Starts {@code command}, appending both stdout and stderr to {@code logFile}. */
    @Override
    public Process launch(List<String> command, Path logFile) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        ProcessBuilder.Redirect log = ProcessBuilder.Redirect.appendTo(logFile.toFile());
        pb.redirectOutput(log);
        pb.redirectError(log);
        return pb.start();
    }
}
