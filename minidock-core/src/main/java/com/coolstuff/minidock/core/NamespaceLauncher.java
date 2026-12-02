package com.coolstuff.minidock.core;

import java.util.ArrayList;
import java.util.List;

/** Builds the unshare + chroot argv that runs a container's command in fresh namespaces. */
public class NamespaceLauncher {

    private static final List<String> NAMESPACE_FLAGS = List.of(
            "unshare", "--mount", "--uts", "--ipc", "--pid", "--net", "--fork", "--mount-proc");

    public static List<String> buildCommand(ContainerSpec spec) {
        List<String> argv = new ArrayList<>(NAMESPACE_FLAGS);
        argv.add("chroot");
        argv.add(spec.rootfs().toString());
        argv.addAll(spec.command());
        return List.copyOf(argv);
    }
}
