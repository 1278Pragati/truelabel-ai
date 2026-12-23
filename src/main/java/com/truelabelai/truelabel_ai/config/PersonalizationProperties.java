package com.truelabelai.truelabel_ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.personalization.conditions")
public class PersonalizationProperties {

    private DiabetesProperties diabetes = new DiabetesProperties();
    private HypertensionProperties hypertension = new HypertensionProperties();
    private HighCholesterolProperties highCholesterol = new HighCholesterolProperties();

    @Getter
    @Setter
    public static class DiabetesProperties {
        private double cautionSugarG = 5.0;
        private double avoidSugarG = 22.5;
        private double avoidAddedSugarG = 10.0;
    }

    @Getter
    @Setter
    public static class HypertensionProperties {
        private double cautionSodiumMg = 300.0;
        private double avoidSodiumMg = 600.0;
    }

    @Getter
    @Setter
    public static class HighCholesterolProperties {
        private double cautionSatFatG = 1.5;
        private double avoidSatFatG = 5.0;
        private double cautionTransFatG = 0.0;
    }
}
