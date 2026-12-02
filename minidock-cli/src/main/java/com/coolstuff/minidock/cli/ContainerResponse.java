package com.coolstuff.minidock.cli;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ContainerResponse(
        String id,
        String status,
        long pid,
        List<String> command,
        String rootfs,
        String createdAt) {
}
