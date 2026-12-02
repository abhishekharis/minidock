package com.coolstuff.minidock.api.dto;

import com.coolstuff.minidock.core.Container;
import java.time.Instant;
import java.util.List;

public record ContainerResponse(
        String id,
        String status,
        long pid,
        List<String> command,
        String rootfs,
        Instant createdAt) {

    public static ContainerResponse from(Container c) {
        return new ContainerResponse(
                c.id(),
                c.status().name(),
                c.pid(),
                c.spec().command(),
                c.spec().rootfs().toString(),
                c.createdAt());
    }
}
