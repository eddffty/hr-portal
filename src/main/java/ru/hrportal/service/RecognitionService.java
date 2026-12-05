package ru.hrportal.service;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.hrportal.exception.DomainException;
import ru.hrportal.model.*;
import ru.hrportal.repository.UserRepository;

@Service
public class RecognitionService {
  private final UserRepository users;
  private final NotificationService notifications;
  private final AuditService audit;

  public RecognitionService(
      UserRepository users, NotificationService notifications, AuditService audit) {
    this.users = users;
    this.notifications = notifications;
    this.audit = audit;
  }

  public record Input(
      @NotNull @DecimalMin("1.0") @DecimalMax("5.0") @Digits(integer = 1, fraction = 1)
          BigDecimal score,
      @Size(max = 100) String achievement) {}

  public void update(String actor, String login, Input input) {
    if (!users.find(actor).map(a -> a.active() && a.profile().isManager()).orElse(false))
      throw new DomainException(HttpStatus.FORBIDDEN, "Недостаточно прав");
    UserAccount account =
        users
            .find(login)
            .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "Сотрудник не найден"));
    DomainException.check(account.profile().role() == Role.EMPLOYEE, "Выберите сотрудника");
    DomainException.check(
        input != null
            && input.score() != null
            && input.score().compareTo(BigDecimal.ONE) >= 0
            && input.score().compareTo(BigDecimal.valueOf(5)) <= 0
            && input.score().stripTrailingZeros().scale() <= 1,
        "Рейтинг: от 1,0 до 5,0 с шагом 0,1");
    String achievement = input.achievement() == null ? "" : input.achievement().trim();
    DomainException.check(achievement.length() <= 100, "Достижение: не более 100 символов");
    var achievements = new ArrayList<>(account.profile().achievements());
    boolean added = !achievement.isEmpty() && !achievements.contains(achievement);
    if (added) {
      DomainException.check(achievements.size() < 50, "Можно добавить не более 50 достижений");
      achievements.add(achievement);
    }
    double score = input.score().doubleValue();
    boolean changed = Double.compare(score, account.profile().score()) != 0;
    if (!changed && !added) return;
    users.save(
        new UserAccount(
            account.profile().withRecognition(score, achievements),
            account.salt(),
            account.passwordHash(),
            account.active()));
    if (changed)
      notifications.send(
          login, "Руководитель изменил ваш рейтинг: " + input.score().toPlainString() + " из 5");
    if (added) notifications.send(login, "Вам добавлено достижение: " + achievement);
    audit.record(
        actor,
        "UPDATE_RECOGNITION",
        login + "; score=" + input.score() + "; achievement=" + achievement);
  }
}
