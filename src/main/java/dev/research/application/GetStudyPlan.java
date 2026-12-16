package dev.research.application;

import java.util.List;

@FunctionalInterface
public interface GetStudyPlan {
    Plan get();

    record Plan(List<String> strategies, int topK, int questions) {
        public Plan {
            strategies = List.copyOf(strategies);
        }

        public int plannedResponses() {
            return questions * strategies.size();
        }
    }

    static Plan baseline() {
        return new Plan(List.of("keyword", "semantic"), 5, 30);
    }
}
