package com.truelabelai.truelabel_ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.mail")
public class MailProperties {

    private boolean enabled = false;
    private String frontendBaseUrl = "http://localhost:4200";
    private String host = "";
    private int port = 587;
    private String username = "";
    private String password = "";
    private String from = "no-reply@truelabel.ai";
    private boolean auth = true;
    private boolean starttls = true;
    private boolean ssl = false;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 10000;
}
