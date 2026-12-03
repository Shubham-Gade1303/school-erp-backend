package com.schooleERP.service;

import com.schooleERP.dto.*;

import java.util.List;

public interface UserService {

    UserResponse createUser(UserCreateRequest request);

    List<UserResponse> listUsers();

    UserResponse getUserById(Long id);

    UserResponse getCurrentUser(String username);

    UserResponse updateUser(
            Long id,
            UserUpdateRequest request,
            String currentUsername
    );

    UserResponse updateStatus(
            Long id,
            UserStatusRequest request,
            String currentUsername
    );

    void changePassword(
            String username,
            ChangePasswordRequest request
    );

    void resetPassword(
            Long id,
            ResetPasswordRequest request,
            String currentUsername
    );
}