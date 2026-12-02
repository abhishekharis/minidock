package com.coolstuff.minidock.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.coolstuff.minidock.core.Container;
import com.coolstuff.minidock.core.ContainerAlreadyExistsException;
import com.coolstuff.minidock.core.ContainerNotFoundException;
import com.coolstuff.minidock.core.ContainerRuntime;
import com.coolstuff.minidock.core.ContainerSpec;
import com.coolstuff.minidock.core.ContainerStatus;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ContainerController.class)
class ContainerControllerTest {

    @TempDir
    static Path rootfs;

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ContainerRuntime runtime;

    private Container sampleContainer(String id, ContainerStatus status) {
        ContainerSpec spec = new ContainerSpec(id, List.of("/bin/sh"), rootfs, OptionalLong.empty(), OptionalLong.empty());
        Container c = mock(Container.class);
        when(c.id()).thenReturn(id);
        when(c.status()).thenReturn(status);
        when(c.spec()).thenReturn(spec);
        when(c.createdAt()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
        return c;
    }

    private String createBody(String id) {
        return "{\"id\":\"" + id + "\",\"command\":[\"/bin/sh\"],\"rootfs\":\"" + rootfs + "\"}";
    }

    @Test
    void createReturns201WithContainerId() throws Exception {
        Container sample = sampleContainer("c1", ContainerStatus.CREATED);
        when(runtime.create(any())).thenReturn(sample);
        mockMvc.perform(post("/containers").contentType(MediaType.APPLICATION_JSON).content(createBody("c1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("c1"))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void createDuplicateReturns409() throws Exception {
        when(runtime.create(any())).thenThrow(new ContainerAlreadyExistsException("c1"));
        mockMvc.perform(post("/containers").contentType(MediaType.APPLICATION_JSON).content(createBody("c1")))
                .andExpect(status().isConflict());
    }

    @Test
    void createWithNonexistentRootfsReturns400() throws Exception {
        mockMvc.perform(post("/containers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"c1\",\"command\":[\"/bin/sh\"],\"rootfs\":\"/does/not/exist\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listReturnsContainers() throws Exception {
        Container sample = sampleContainer("c1", ContainerStatus.RUNNING);
        when(runtime.list()).thenReturn(List.of(sample));
        mockMvc.perform(get("/containers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("c1"))
                .andExpect(jsonPath("$[0].status").value("RUNNING"));
    }

    @Test
    void getKnownContainerReturns200() throws Exception {
        Container sample = sampleContainer("c1", ContainerStatus.RUNNING);
        when(runtime.list()).thenReturn(List.of(sample));
        mockMvc.perform(get("/containers/c1")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value("c1"));
    }

    @Test
    void getUnknownContainerReturns404() throws Exception {
        when(runtime.list()).thenReturn(List.of());
        mockMvc.perform(get("/containers/ghost")).andExpect(status().isNotFound());
    }

    @Test
    void stopReturns200() throws Exception {
        Container sample = sampleContainer("c1", ContainerStatus.STOPPED);
        when(runtime.stop("c1")).thenReturn(sample);
        mockMvc.perform(post("/containers/c1/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED"));
    }

    @Test
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete("/containers/c1")).andExpect(status().isNoContent());
    }

    @Test
    void deleteWhileRunningReturns409() throws Exception {
        doThrow(new IllegalStateException("still running")).when(runtime).remove("c1");
        mockMvc.perform(delete("/containers/c1")).andExpect(status().isConflict());
    }

    @Test
    void logsReturnsPlainText() throws Exception {
        when(runtime.logs("c1")).thenReturn("hello\n");
        mockMvc.perform(get("/containers/c1/logs"))
                .andExpect(status().isOk())
                .andExpect(content().string("hello\n"));
    }

    @Test
    void logsForUnknownContainerReturns404() throws Exception {
        when(runtime.logs("ghost")).thenThrow(new ContainerNotFoundException("ghost"));
        mockMvc.perform(get("/containers/ghost/logs")).andExpect(status().isNotFound());
    }
}
