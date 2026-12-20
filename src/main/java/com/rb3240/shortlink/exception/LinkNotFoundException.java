package com.rb3240.shortlink.exception;

/**
 * 短码查不到对应的记录。
 */
public class LinkNotFoundException extends RuntimeException {

    public LinkNotFoundException(String shortCode) {
        super("短码不存在：" + shortCode);
    }
}
