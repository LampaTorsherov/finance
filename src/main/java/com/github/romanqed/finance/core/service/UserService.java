package com.github.romanqed.finance.core.service;

import com.github.romanqed.finance.core.model.User;

public interface UserService {

    User register(String login, String password);

    User login(String login, String password);

    User get(String login);
}
