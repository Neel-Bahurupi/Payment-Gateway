package com.project.payment_gateway.operations.test;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("webhook")
@Slf4j
public class TestWebhook {

    @PostMapping("success")
    public void success() {
        log.info("Webhook delivered successfully");
    }
}
