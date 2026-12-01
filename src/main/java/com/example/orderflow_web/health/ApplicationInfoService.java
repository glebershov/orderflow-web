package com.example.orderflow_web.health;

import org.springframework.stereotype.Service;

@Service
public class ApplicationInfoService {
    public String getApplicationName() {
        return "orderflow";
    }
}
