package com.conpet.qqbot.qq;

@FunctionalInterface
public interface AccessTokenSupplier {
    String authorization();
}
