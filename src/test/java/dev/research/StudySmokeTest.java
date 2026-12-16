package dev.research;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class StudySmokeTest {
    @Test
    void exposesThePairedStudyDesign(@Autowired MockMvc mvc) throws Exception {
        mvc.perform(get("/api/v1/study-plan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategies[0]").value("keyword"))
                .andExpect(jsonPath("$.strategies[1]").value("semantic"))
                .andExpect(jsonPath("$.topK").value(5))
                .andExpect(jsonPath("$.questions").value(30))
                .andExpect(jsonPath("$.plannedResponses").value(60));
    }
}
