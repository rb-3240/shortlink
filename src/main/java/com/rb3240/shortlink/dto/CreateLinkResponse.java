package com.rb3240.shortlink.dto;

import com.rb3240.shortlink.model.Link;

import java.time.LocalDateTime;

/**
 * POST /api/links 的返回体。
 */
public record CreateLinkResponse(
        String shortCode,
        String shortUrl,
        String originalUrl,
        LocalDateTime createdAt,
        LocalDateTime expiresAt
) {
    public static CreateLinkResponse from(Link link, String baseUrl) {
        return new CreateLinkResponse(
                link.getShortCode(),
                baseUrl + "/" + link.getShortCode(),
                link.getOriginalUrl(),
                link.getCreatedAt(),
                link.getExpiresAt()
        );
    }
}
