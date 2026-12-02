package com.coolstuff.minidock.api;

import com.coolstuff.minidock.core.CgroupController;
import com.coolstuff.minidock.core.ContainerRuntime;
import com.coolstuff.minidock.core.NamespaceLauncher;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RuntimeConfig {

    @Bean
    public ContainerRuntime containerRuntime(
            @Value("${minidock.cgroup-root:/sys/fs/cgroup/minidock}") String cgroupRoot,
            @Value("${minidock.log-dir:/var/log/minidock}") String logDir) {
        return new ContainerRuntime(
                new CgroupController(Path.of(cgroupRoot)), new NamespaceLauncher(), Path.of(logDir));
    }
}
