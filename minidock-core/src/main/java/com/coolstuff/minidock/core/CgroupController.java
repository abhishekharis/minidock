package com.coolstuff.minidock.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Stream;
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

    /** Appends {@code pid} as a line to {@code cgroupDir/cgroup.procs}. */
    public void attach(Path cgroupDir, long pid) throws IOException {
        Files.writeString(cgroupDir.resolve("cgroup.procs"), pid + System.lineSeparator(),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /**
     * Removes the cgroup directory. Refuses (IllegalStateException) while cgroup.procs still
     * lists a live pid. On real cgroupfs an empty cgroup is removed with a plain rmdir; for
     * plain-directory roots (tests) the leftover files are removed first.
     */
    public void delete(Path cgroupDir) throws IOException {
        Path procs = cgroupDir.resolve("cgroup.procs");
        if (Files.exists(procs)) {
            for (String line : Files.readAllLines(procs)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                long pid;
                try {
                    pid = Long.parseLong(trimmed);
                } catch (NumberFormatException e) {
                    continue;
                }
                if (ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) {
                    throw new IllegalStateException("cgroup " + cgroupDir + " still has live pid " + pid);
                }
            }
        }
        try {
            Files.deleteIfExists(cgroupDir);
        } catch (DirectoryNotEmptyException e) {
            try (Stream<Path> children = Files.list(cgroupDir)) {
                for (Path child : (Iterable<Path>) children::iterator) {
                    Files.deleteIfExists(child);
                }
            }
            Files.deleteIfExists(cgroupDir);
        }
    }

    private static void requirePositiveIfPresent(OptionalLong limit, String name) {
        if (limit.isPresent() && limit.getAsLong() <= 0) {
            throw new IllegalArgumentException(name + " must be positive, got " + limit.getAsLong());
        }
    }
}
