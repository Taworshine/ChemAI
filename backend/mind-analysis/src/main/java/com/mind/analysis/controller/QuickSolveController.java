package com.mind.analysis.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.mind.common.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * 练习页快速答疑：仅转发当前题目，不创建会话，也不写入任何数据库表。
 */
@RestController
@RequestMapping("/api/quick-solve")
public class QuickSolveController {

    private final RestTemplate restTemplate;
    private final String aiServiceUrl;

    public QuickSolveController(@Value("${ai.service.url:http://localhost:8000}") String aiServiceUrl) {
        this.aiServiceUrl = aiServiceUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(180000);
        this.restTemplate = new RestTemplate(factory);
    }

    @PostMapping
    public Result<Map<String, Object>> quickSolve(@RequestBody Map<String, Object> request) {
        StpUtil.checkLogin();
        try {
            Map<String, Object> response = restTemplate.postForObject(
                    aiServiceUrl + "/api/quick-solve", request, Map.class);
            if (response == null) return Result.error("AI 服务未返回内容");
            return Result.ok(response);
        } catch (RestClientException e) {
            return Result.error("AI 服务暂时不可用，请使用页面内置解析");
        }
    }
}
