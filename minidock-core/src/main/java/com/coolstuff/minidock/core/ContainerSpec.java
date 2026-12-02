package com.coolstuff.minidock.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;

public record ContainerSpec(
        String id,
        List<String> command,
        Path rootfs,
        OptionalLong cpuMaxMicros,
        OptionalLong memoryLimitBytes) {

    public ContainerSpec {
        // id becomes a cgroup dir name and a log file name: reject anything path-like.
        if (id == null || !id.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,63}") || id.contains("..")) {
            throw new IllegalArgumentException("invalid container id: " + id);
        }
        command = List.copyOf(command);
        if (command.isEmpty()) {
            throw new IllegalArgumentException("command must not be empty");
        }
        if (rootfs == null || !rootfs.isAbsolute()) {
            throw new IllegalArgumentException("rootfs must be an absolute path: " + rootfs);
        }
        if (!Files.exists(rootfs)) {
            throw new IllegalArgumentException("rootfs does not exist: " + rootfs);
        }
    }
}
