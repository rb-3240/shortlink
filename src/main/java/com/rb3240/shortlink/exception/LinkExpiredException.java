package com.rb3240.shortlink.exception;

/**
 * 短链已超过过期时间。
 */
public class LinkExpiredException extends RuntimeException {

    public LinkExpiredException(String shortCode) {
        super("短链已过期：" + shortCode);
    }
}
