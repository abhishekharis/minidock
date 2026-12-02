package com.coolstuff.minidock.api.dto;

import java.util.List;

public record CreateContainerRequest(
        String id,
        List<String> command,
        String rootfs,
        Long cpuMaxMicros,
        Long memoryLimitBytes) {
}
