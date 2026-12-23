package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.entity.User;

import java.util.Optional;

public interface CurrentUserProvider {

    Long getCurrentUserId();

    User getCurrentUser();

    Optional<User> getOptionalCurrentUser();
}
