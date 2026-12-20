package com.rb3240.shortlink.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * POST /api/links 的请求体。
 * 例如：{"url": "https://example.com", "expiresAt": "2027-01-01T00:00:00"}
 * expiresAt 可以不传，表示永不过期。
 */
public record CreateLinkRequest(
        @NotBlank(message = "url 不能为空")
        @Size(max = 2048, message = "url 太长，最多 2048 个字符")
        String url,

        LocalDateTime expiresAt
) {
}
