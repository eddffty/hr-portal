package ru.hrportal.service;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.hrportal.exception.DomainException;
import ru.hrportal.model.*;
import ru.hrportal.repository.UserRepository;

@Service
public class AccountService {
  private final UserRepository users;
  private final PasswordHasher passwords;

  public AccountService(UserRepository users, PasswordHasher passwords) {
    this.users = users;
    this.passwords = passwords;
  }

  public UserProfile authenticate(String login, String password) {
    UserAccount user = users.find(login.trim().toLowerCase(Locale.ROOT)).orElse(null);
    UserAccount candidate = user == null ? users.findAll().get(0) : user;
    boolean valid = passwords.matches(password, candidate.salt(), candidate.passwordHash());
    if (user == null || !valid || !user.active())
      throw new DomainException(HttpStatus.UNAUTHORIZED, "Неверный логин или пароль");
    return profile(user.profile().login());
  }

  public UserProfile profile(String login) {
    UserProfile profile =
        users
            .find(login)
            .orElseThrow(() -> new DomainException(HttpStatus.UNAUTHORIZED, "Войдите в систему"))
            .profile();
    return profile.role() == Role.EMPLOYEE
        ? rating().stream()
            .filter(p -> p.login().equals(login))
            .findFirst()
            .orElse(profile.withRank(0))
        : profile;
  }

  public List<UserProfile> all() {
    return users.findAll().stream().filter(UserAccount::active).map(UserAccount::profile).toList();
  }

  public UserProfile activeProfile(String login) {
    if (!users.find(login).map(UserAccount::active).orElse(false))
      throw new DomainException(HttpStatus.UNAUTHORIZED, "Учётная запись отключена");
    return profile(login);
  }

  public List<UserProfile> rating() {
    List<UserProfile> sorted =
        all().stream()
            .filter(p -> p.role() == Role.EMPLOYEE)
            .sorted(
                Comparator.comparingDouble(UserProfile::score)
                    .reversed()
                    .thenComparing(UserProfile::login))
            .toList();
    return java.util.stream.IntStream.range(0, sorted.size())
        .mapToObj(i -> sorted.get(i).withRank(i + 1))
        .toList();
  }
}
