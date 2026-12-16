package dev.research;

import dev.research.application.GetStudyPlan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ResearchApplication {
    public static void main(String[] args) {
        SpringApplication.run(ResearchApplication.class, args);
    }

    @Bean
    GetStudyPlan studyPlan() {
        return GetStudyPlan::baseline;
    }
}
