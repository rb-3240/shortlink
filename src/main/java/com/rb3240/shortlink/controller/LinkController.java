package com.rb3240.shortlink.controller;

import com.rb3240.shortlink.dto.CreateLinkRequest;
import com.rb3240.shortlink.dto.CreateLinkResponse;
import com.rb3240.shortlink.service.ShortLinkService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * 短链相关接口。
 */
@RestController
@RequestMapping("/api/links")
public class LinkController {

    private final ShortLinkService shortLinkService;

    public LinkController(ShortLinkService shortLinkService) {
        this.shortLinkService = shortLinkService;
    }

    /**
     * 创建短链。
     * 请求：POST /api/links  {"url": "https://example.com"}
     * 返回：201 Created + 短码、完整短链地址等信息
     */
    @PostMapping
    public ResponseEntity<CreateLinkResponse> create(@Valid @RequestBody CreateLinkRequest request) {
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        CreateLinkResponse response = shortLinkService.create(request.url(), request.expiresAt(), baseUrl);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
