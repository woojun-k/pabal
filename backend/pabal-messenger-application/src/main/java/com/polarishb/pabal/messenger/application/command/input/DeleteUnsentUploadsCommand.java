package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

import java.time.Duration;

/** @param minimumAge 올린 지 이만큼 지나도록 보내지 않은 것만 지운다 */
public record DeleteUnsentUploadsCommand(Duration minimumAge) implements Command {}
