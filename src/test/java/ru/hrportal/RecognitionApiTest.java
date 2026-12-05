package ru.hrportal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecognitionApiTest {
  @Autowired MockMvc mvc;

  private MockHttpSession login(String login) {
    var session = new MockHttpSession();
    session.setAttribute("user", login);
    return session;
  }

  @Test
  void managerUpdatesScoreAndAchievementAndRankIsRecalculated() throws Exception {
    mvc.perform(
            put("/api/staff/glukhov/recognition")
                .session(login("manager"))
                .contentType("application/json")
                .content("{\"score\":5.0,\"achievement\":\"Помощь команде\"}"))
        .andExpect(status().isOk());
    mvc.perform(get("/api/profile").session(login("glukhov")))
        .andExpect(jsonPath("$.score").value(5.0))
        .andExpect(jsonPath("$.rank").value(1))
        .andExpect(
            jsonPath("$.achievements").value(org.hamcrest.Matchers.hasItem("Помощь команде")))
        .andExpect(
            jsonPath("$.achievements").value(org.hamcrest.Matchers.hasItem("Отличный старт")));
    mvc.perform(get("/api/rating").session(login("manager")))
        .andExpect(jsonPath("$[0].login").value("glukhov"))
        .andExpect(jsonPath("$[0].rank").value(1));
    mvc.perform(get("/api/notifications").session(login("glukhov")))
        .andExpect(
            jsonPath("$[*].text")
                .value(org.hamcrest.Matchers.hasItem("Вам добавлено достижение: Помощь команде")));
  }

  @Test
  void otherRolesCannotChangeRecognition() throws Exception {
    for (String actor : java.util.List.of("glukhov", "scheduler"))
      mvc.perform(
              put("/api/staff/glukhov/recognition")
                  .session(login(actor))
                  .contentType("application/json")
                  .content("{\"score\":5.0}"))
          .andExpect(status().isForbidden());
    mvc.perform(
            put("/api/staff/glukhov/recognition")
                .contentType("application/json")
                .content("{\"score\":5}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void invalidScoresAreRejectedAndNonEmployeesCannotBeRated() throws Exception {
    for (String score : java.util.List.of("0.9", "5.1", "4.55", "null"))
      mvc.perform(
              put("/api/staff/glukhov/recognition")
                  .session(login("manager"))
                  .contentType("application/json")
                  .content("{\"score\":" + score + "}"))
          .andExpect(status().isBadRequest());
    mvc.perform(
            put("/api/staff/manager/recognition")
                .session(login("manager"))
                .contentType("application/json")
                .content("{\"score\":5}"))
        .andExpect(status().isConflict());
  }

  @Test void unifiedEditSavesEmployeeAndRecognitionWithManagerPermissions() throws Exception {
    String body = """
        {"employee":{"login":"glukhov","name":"Павел Глухов","position":"Старший специалист",
        "department":"ИТ","email":"glukhov@example.test","password":"","active":true},
        "recognition":{"score":4.8,"achievement":"Поддержка коллег"}}
        """;
    mvc.perform(put("/api/staff/edit").session(login("scheduler"))
        .contentType("application/json").content(body)).andExpect(status().isForbidden());
    mvc.perform(put("/api/staff/edit").session(login("manager"))
        .contentType("application/json").content(body)).andExpect(status().isOk());
    mvc.perform(get("/api/profile").session(login("glukhov")))
        .andExpect(jsonPath("$.position").value("Старший специалист"))
        .andExpect(jsonPath("$.score").value(4.8))
        .andExpect(jsonPath("$.achievements").value(org.hamcrest.Matchers.hasItem("Поддержка коллег")));
  }
}
