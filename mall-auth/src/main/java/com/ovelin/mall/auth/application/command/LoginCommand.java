package com.ovelin.mall.auth.application.command;

public record LoginCommand(String type, String identifier, String password, String verifyCode) {
}
