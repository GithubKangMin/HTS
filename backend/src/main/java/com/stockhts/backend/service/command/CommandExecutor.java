package com.stockhts.backend.service.command;

import java.util.List;

public interface CommandExecutor {

    CommandResult execute(List<String> command);
}
