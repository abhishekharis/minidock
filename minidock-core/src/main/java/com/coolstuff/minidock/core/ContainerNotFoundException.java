package com.coolstuff.minidock.core;

public class ContainerNotFoundException extends RuntimeException {

    public ContainerNotFoundException(String id) {
        super("container not found: " + id);
    }
}
