package com.stockhts.backend.service.command;

public record CommandResult(int exitCode, String stdout, String stderr) {

    public String combinedOutput() {
        return (stdout == null ? "" : stdout) + "\n" + (stderr == null ? "" : stderr);
    }
}
