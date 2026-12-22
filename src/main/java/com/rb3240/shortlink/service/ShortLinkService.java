package com.rb3240.shortlink.service;

import com.rb3240.shortlink.dto.CreateLinkResponse;
import com.rb3240.shortlink.exception.LinkExpiredException;
import com.rb3240.shortlink.exception.LinkNotFoundException;
import com.rb3240.shortlink.mapper.LinkMapper;
import com.rb3240.shortlink.model.Link;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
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

    /** Redis 缓存键前缀：以后要按前缀批量清理缓存时用得上 */
    private static final String CACHE_KEY_PREFIX = "short:code:";
    /** 默认缓存时长：未设置过期时间的短链，缓存 1 小时 */
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    private final SecureRandom random = new SecureRandom();
    private final LinkMapper linkMapper;
    private final StringRedisTemplate redisTemplate;

    public ShortLinkService(LinkMapper linkMapper, StringRedisTemplate redisTemplate) {
        this.linkMapper = linkMapper;
        this.redisTemplate = redisTemplate;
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
     * 先查 Redis 缓存，命中就直接返回（省掉一次数据库查询）；
     * 未命中再查 MySQL，并把结果写回 Redis。
     * 查不到抛 LinkNotFoundException，已过期抛 LinkExpiredException。
     */
    @Transactional
    public String resolve(String shortCode) {
        String cacheKey = CACHE_KEY_PREFIX + shortCode;

        // 1. 先查 Redis。缓存里存的是 "id|原始网址"，用 | 分隔，避免再查一次主表拿 id
        String cached = cacheGet(cacheKey);
        if (cached != null) {
            int sep = cached.indexOf('|');
            if (sep > 0) {
                try {
                    Long id = Long.valueOf(cached.substring(0, sep));
                    String url = cached.substring(sep + 1);
                    // 访问计数仍要走数据库：缓存只用来省读，不承担“计数准确”的责任
                    linkMapper.incrementClickCount(id);
                    linkMapper.insertClick(id);
                    return url;
                } catch (NumberFormatException ignored) {
                    // 缓存内容被写坏了，当作未命中，走下面查库的流程
                }
            }
        }

        // 2. 缓存没有，回查 MySQL
        Link link = linkMapper.findByShortCode(shortCode);
        if (link == null) {
            throw new LinkNotFoundException(shortCode);
        }
        if (link.getExpiresAt() != null && link.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new LinkExpiredException(shortCode);
        }

        // 3. 写回缓存：TTL 取 1 小时和“剩余有效期”中较小的一个，
        //    保证缓存不会活得比链接本身还久（否则过期后还会被缓存放行）
        Duration ttl = CACHE_TTL;
        if (link.getExpiresAt() != null) {
            Duration remaining = Duration.between(LocalDateTime.now(), link.getExpiresAt());
            if (remaining.compareTo(ttl) < 0) {
                ttl = remaining;
            }
        }
        cacheSet(cacheKey, link.getId() + "|" + link.getOriginalUrl(), ttl);

        linkMapper.incrementClickCount(link.getId());
        linkMapper.insertClick(link.getId());
        return link.getOriginalUrl();
    }

    /** 读缓存：Redis 不可用时返回 null，让主流程退回查库，不因为缓存故障拖垮跳转 */
    private String cacheGet(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (DataAccessException e) {
            return null;
        }
    }

    /** 写缓存：失败了也不影响本次跳转，下次访问再回填即可 */
    private void cacheSet(String key, String value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, value, ttl);
        } catch (DataAccessException ignored) {
        }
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
