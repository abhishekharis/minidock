package com.coolstuff.minidock.api;

import com.coolstuff.minidock.api.dto.ContainerResponse;
import com.coolstuff.minidock.api.dto.CreateContainerRequest;
import com.coolstuff.minidock.core.Container;
import com.coolstuff.minidock.core.ContainerAlreadyExistsException;
import com.coolstuff.minidock.core.ContainerNotFoundException;
import com.coolstuff.minidock.core.ContainerRuntime;
import com.coolstuff.minidock.core.ContainerSpec;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/containers")
public class ContainerController {

    private final ContainerRuntime runtime;

    public ContainerController(ContainerRuntime runtime) {
        this.runtime = runtime;
    }

    @PostMapping
    public ResponseEntity<ContainerResponse> create(@RequestBody CreateContainerRequest req) {
        if (req.command() == null || req.rootfs() == null) {
            throw new IllegalArgumentException("command and rootfs are required");
        }
        ContainerSpec spec = new ContainerSpec(
                req.id(),
                req.command(),
                Path.of(req.rootfs()),
                req.cpuMaxMicros() == null ? OptionalLong.empty() : OptionalLong.of(req.cpuMaxMicros()),
                req.memoryLimitBytes() == null ? OptionalLong.empty() : OptionalLong.of(req.memoryLimitBytes()));
        Container created = runtime.create(spec);
        return ResponseEntity.status(HttpStatus.CREATED).body(ContainerResponse.from(created));
    }

    @GetMapping
    public List<ContainerResponse> list() {
        return runtime.list().stream().map(ContainerResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ContainerResponse get(@PathVariable String id) {
        return runtime.list().stream()
                .filter(c -> c.id().equals(id))
                .findFirst()
                .map(ContainerResponse::from)
                .orElseThrow(() -> new ContainerNotFoundException(id));
    }

    @PostMapping("/{id}/start")
    public ContainerResponse start(@PathVariable String id) {
        return ContainerResponse.from(runtime.start(id));
    }

    @PostMapping("/{id}/stop")
    public ContainerResponse stop(@PathVariable String id) {
        return ContainerResponse.from(runtime.stop(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@PathVariable String id) {
        runtime.remove(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/{id}/logs", produces = MediaType.TEXT_PLAIN_VALUE)
    public String logs(@PathVariable String id) {
        return runtime.logs(id);
    }

    @ExceptionHandler(ContainerNotFoundException.class)
    public ResponseEntity<Map<String, String>> notFound(ContainerNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler({ContainerAlreadyExistsException.class, IllegalStateException.class})
    public ResponseEntity<Map<String, String>> conflict(RuntimeException e) {
        return error(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(UncheckedIOException.class)
    public ResponseEntity<Map<String, String>> io(UncheckedIOException e) {
        if (e.getCause() instanceof java.nio.file.FileAlreadyExistsException) {
            return error(HttpStatus.CONFLICT, e);
        }
        return error(HttpStatus.INTERNAL_SERVER_ERROR, e);
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, Exception e) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", String.valueOf(e.getMessage())));
    }
}
