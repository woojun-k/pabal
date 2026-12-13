package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

public record DeleteDueRoomsCommand(int limit) implements Command {
}
