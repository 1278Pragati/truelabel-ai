package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.UserResponse;
import com.truelabelai.truelabel_ai.enums.Role;

public interface UserService {

    UserResponse getCurrentUserProfile();

    void incrementTokenVersion(Long userId);

    void updateRole(Long userId, Role newRole);

    void setEnabled(Long userId, boolean enabled);

    void changePassword(Long userId, String newPassword);

    void deleteCurrentUser(String password);

    com.truelabelai.truelabel_ai.dto.response.UserDataExportResponse exportCurrentUserData();

    void changeCurrentUserPassword(String currentPassword, String newPassword);
}
