package dev.research.web;

import dev.research.application.GetStudyPlan;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StudyController {
    private final GetStudyPlan study;

    public StudyController(GetStudyPlan study) {
        this.study = study;
    }

    public record Response(List<String> strategies, int topK, int questions, int plannedResponses) {}

    @GetMapping("/api/v1/study-plan")
    public Response plan() {
        var plan = study.get();
        return new Response(plan.strategies(), plan.topK(), plan.questions(), plan.plannedResponses());
    }
}
