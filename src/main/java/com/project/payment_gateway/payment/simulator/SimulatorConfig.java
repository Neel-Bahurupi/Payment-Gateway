package com.project.payment_gateway.payment.simulator;

import com.project.payment_gateway.common.enums.ChaosMethod;
import com.project.payment_gateway.common.enums.PaymentMethod;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "payment.simulator")
@Getter
@Setter
public class SimulatorConfig {

    private Integer pollIntervalMs = 2000; // Default to 2000 ms
    private ChaosMethod chaosMode = ChaosMethod.NORMAL;
    private Map<String, MethodSimulationConfig> methodSimulations = new HashMap<>();

    public SimulatorConfig.MethodSimulationConfig configFor(PaymentMethod method) {
        return methodSimulations.getOrDefault(method.name(), new MethodSimulationConfig());
    }

    @Getter
    @Setter
    public static class MethodSimulationConfig {
        private Integer minDelaySeconds = 1;
        private Integer maxDelaySeconds = 5;
        private Integer successRate = 80;
    }
}
