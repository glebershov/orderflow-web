package com.example.orderflow_web.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final ApplicationInfoService applicationInfoService;

    public HealthController(ApplicationInfoService applicationInfoService) {
        this.applicationInfoService = applicationInfoService;
    }

    @GetMapping("/health-demo")
    public HealthResponse health() {
        System.out.println(applicationInfoService.getApplicationName());
        return new HealthResponse("ok");
    }
}
