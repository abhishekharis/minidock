package com.coolstuff.minidock.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;

/**
 * Manages a single container's cgroup v2 directory via plain file I/O against a configurable
 * root. In production {@code cgroupRoot} is the real {@code /sys/fs/cgroup/minidock}; in tests
 * it is a temp directory, so none of this class's behavior depends on actually running under
 * Linux cgroups v2.
 */
public class CgroupController {

    private static final String CPU_MAX_PERIOD_MICROS = "100000";

    private final Path cgroupRoot;

    public CgroupController(Path cgroupRoot) {
        this.cgroupRoot = cgroupRoot;
    }

    /**
     * Creates {@code cgroupRoot/<spec.id()>} and writes whichever limit files the spec
     * specifies. Both limits are validated before anything is written to disk: either every
     * requested file (and the directory itself) gets created, or nothing does and an
     * {@link IllegalArgumentException} is thrown.
     */
    public Path create(ContainerSpec spec) throws IOException {
        requirePositiveIfPresent(spec.cpuMaxMicros(), "cpuMaxMicros");
        requirePositiveIfPresent(spec.memoryLimitBytes(), "memoryLimitBytes");

        Path dir = cgroupRoot.resolve(spec.id());
        Files.createDirectories(cgroupRoot);
        Files.createDirectory(dir); // throws FileAlreadyExistsException on duplicate id; never reuses a dir

        if (spec.cpuMaxMicros().isPresent()) {
            Files.writeString(dir.resolve("cpu.max"), spec.cpuMaxMicros().getAsLong() + " " + CPU_MAX_PERIOD_MICROS);
        }
        if (spec.memoryLimitBytes().isPresent()) {
            Files.writeString(dir.resolve("memory.max"), Long.toString(spec.memoryLimitBytes().getAsLong()));
        }
        return dir;
    }

    private static void requirePositiveIfPresent(OptionalLong limit, String name) {
        if (limit.isPresent() && limit.getAsLong() <= 0) {
            throw new IllegalArgumentException(name + " must be positive, got " + limit.getAsLong());
        }
    }
}
