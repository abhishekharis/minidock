package com.coolstuff.minidock.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Seam for starting an OS process; tests substitute a fake that needs no root. */
public interface ProcessLauncher {

    Process launch(List<String> command, Path logFile) throws IOException;
}
