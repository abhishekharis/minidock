package com.coolstuff.minidock.core;

import java.time.Instant;

public final class Container {

    private final String id;
    private final ContainerSpec spec;
    private final Instant createdAt;
    private volatile ContainerStatus status = ContainerStatus.CREATED;
    private volatile long pid;

    Container(String id, ContainerSpec spec, Instant createdAt) {
        this.id = id;
        this.spec = spec;
        this.createdAt = createdAt;
    }

    public String id() {
        return id;
    }

    public ContainerSpec spec() {
        return spec;
    }

    public ContainerStatus status() {
        return status;
    }

    public long pid() {
        return pid;
    }

    public Instant createdAt() {
        return createdAt;
    }

    void setStatus(ContainerStatus status) {
        this.status = status;
    }

    void setPid(long pid) {
        this.pid = pid;
    }
}
