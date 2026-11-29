package ru.hrportal.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import ru.hrportal.service.*;

@RestController
@RequestMapping("/api/staff")
public class StaffController {
  private final SessionService sessions;
  private final StaffService staff;
  private final RecognitionService recognition;

  public StaffController(
      SessionService sessions, StaffService staff, RecognitionService recognition) {
    this.sessions = sessions;
    this.staff = staff;
    this.recognition = recognition;
  }

  @GetMapping
  public List<StaffService.Staff> list(HttpServletRequest req) {
    sessions.requirePlanner(req);
    return staff.list();
  }

  @PutMapping("/{login}/recognition")
  public void recognition(
      @PathVariable String login,
      @jakarta.validation.Valid @RequestBody RecognitionService.Input input,
      HttpServletRequest req) {
    recognition.update(sessions.require(req, ru.hrportal.model.Role.MANAGER), login, input);
  }

  public record EditInput(
      @jakarta.validation.constraints.NotNull @jakarta.validation.Valid StaffService.Input employee,
      @jakarta.validation.Valid RecognitionService.Input recognition) {}

  @PutMapping("/edit")
  public void edit(@jakarta.validation.Valid @RequestBody EditInput input, HttpServletRequest req) {
    String actor = sessions.requirePlanner(req);
    if (input.recognition() != null) sessions.require(req, ru.hrportal.model.Role.MANAGER);
    staff.save(input.employee(), false);
    if (input.recognition() != null)
      recognition.update(actor, input.employee().login(), input.recognition());
  }

  @PostMapping
  public void create(@RequestBody StaffService.Input input, HttpServletRequest req) {
    sessions.requirePlanner(req);
    staff.save(input, true);
  }

  @PutMapping
  public void update(@RequestBody StaffService.Input input, HttpServletRequest req) {
    sessions.requirePlanner(req);
    staff.save(input, false);
  }
}
