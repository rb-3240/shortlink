package com.rb3240.shortlink.service;

import com.rb3240.shortlink.dto.CreateLinkResponse;
import com.rb3240.shortlink.exception.LinkExpiredException;
import com.rb3240.shortlink.exception.LinkNotFoundException;
import com.rb3240.shortlink.mapper.LinkMapper;
import com.rb3240.shortlink.model.Link;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.net.URI;
import java.security.SecureRandom;
import java.time.LocalDateTime;

/**
 * 短链核心业务：生成短码、保存记录。
 */
@Service
public class ShortLinkService {

    /** 短码字符集：大小写字母 + 数字，共 62 个字符，6 位就有 62^6 ≈ 568 亿种组合 */
    private static final char[] ALPHABET =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
    private static final int CODE_LENGTH = 6;
    /** 撞码后的最大重试次数 */
    private static final int MAX_RETRY = 5;

    private final SecureRandom random = new SecureRandom();
    private final LinkMapper linkMapper;

    public ShortLinkService(LinkMapper linkMapper) {
        this.linkMapper = linkMapper;
    }

    public CreateLinkResponse create(String url, LocalDateTime expiresAt, String baseUrl) {
        String normalizedUrl = validateUrl(url);

        if (expiresAt != null && expiresAt.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("expiresAt 不能早于当前时间");
        }

        // 撞码就重试：靠数据库 short_code 唯一索引兜底，并发下也不会存进两条一样的短码
        for (int attempt = 0; attempt < MAX_RETRY; attempt++) {
            Link link = new Link();
            link.setShortCode(generateCode());
            link.setOriginalUrl(normalizedUrl);
            link.setExpiresAt(expiresAt);
            try {
                linkMapper.insert(link);
            } catch (DuplicateKeyException e) {
                continue; // 这次生成的短码已被占用，换一个再试
            }
            Link saved = linkMapper.findByShortCode(link.getShortCode());
            return CreateLinkResponse.from(saved, baseUrl);
        }
        throw new IllegalStateException("短码生成失败，请稍后重试");
    }

    /**
     * 根据短码找到原始网址，用于跳转。
     * 查不到抛 LinkNotFoundException，已过期抛 LinkExpiredException。
     */
    @Transactional
    public String resolve(String shortCode) {
        Link link = linkMapper.findByShortCode(shortCode);
        if (link == null) {
            throw new LinkNotFoundException(shortCode);
        }
        if (link.getExpiresAt() != null && link.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new LinkExpiredException(shortCode);
        }
        linkMapper.incrementClickCount(link.getId());
        linkMapper.insertClick(link.getId());
        return link.getOriginalUrl();
    }

    /** 校验网址：必须以 http:// 或 https:// 开头，且能解析成合法 URI */
    private String validateUrl(String url) {
        String trimmed = url == null ? "" : url.trim();
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException("url 必须是 http:// 或 https:// 开头的合法网址");
            }
            return trimmed;
        } catch (java.net.URISyntaxException e) {
            throw new IllegalArgumentException("url 格式不正确：" + trimmed);
        }
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }
}
