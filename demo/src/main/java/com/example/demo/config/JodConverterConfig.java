package com.example.demo.config;

import org.jodconverter.core.DocumentConverter;
import org.jodconverter.core.office.OfficeManager;
import org.jodconverter.local.LocalConverter;
import org.jodconverter.local.office.LocalOfficeManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Khởi động sẵn các tiến trình LibreOffice khi ứng dụng start và giữ chúng chạy nền,
 * nên mỗi lần convert không phải mở LibreOffice mới.
 * Mỗi port trong app.jodconverter.port-numbers là một tiến trình LibreOffice,
 * số port = số file convert được song song.
 */
@Configuration
public class JodConverterConfig {

    @Bean(initMethod = "start", destroyMethod = "stop")
    public OfficeManager officeManager(
            @Value("${app.jodconverter.office-home:}") String officeHome,
            @Value("${app.jodconverter.port-numbers:2002}") int[] portNumbers,
            @Value("${app.jodconverter.task-execution-timeout-ms:120000}") long taskExecutionTimeout,
            @Value("${app.jodconverter.task-queue-timeout-ms:30000}") long taskQueueTimeout,
            @Value("${app.jodconverter.max-tasks-per-process:200}") int maxTasksPerProcess) {

        LocalOfficeManager.Builder builder = LocalOfficeManager.builder()
                .portNumbers(portNumbers)
                .taskExecutionTimeout(taskExecutionTimeout)
                .taskQueueTimeout(taskQueueTimeout)
                // Khởi động lại tiến trình sau N lần convert để tránh rò bộ nhớ của LibreOffice
                .maxTasksPerProcess(maxTasksPerProcess);

        // Để trống thì JODConverter tự dò thư mục cài LibreOffice
        if (StringUtils.hasText(officeHome)) {
            builder.officeHome(officeHome);
        }
        return builder.build();
    }

    @Bean
    public DocumentConverter documentConverter(OfficeManager officeManager) {
        return LocalConverter.builder()
                .officeManager(officeManager)
                .filterChain(new AsianLatinSpacingFilter())
                .build();
    }
}
