package com.coolstuff.minidock.core;

public class ContainerAlreadyExistsException extends RuntimeException {

    public ContainerAlreadyExistsException(String id) {
        super("container already exists: " + id);
    }
}
