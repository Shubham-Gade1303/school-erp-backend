
package com.schooleERP.ServiceImpl;

import com.schooleERP.dto.*;
import com.schooleERP.entity.User;
import com.schooleERP.enums.RoleName;
import com.schooleERP.repository.TeacherRepo;
import com.schooleERP.repository.UserRepo;
import com.schooleERP.service.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepo userRepo;
    private final TeacherRepo teacherRepo;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(
            UserRepo userRepo,
            TeacherRepo teacherRepo,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepo = userRepo;
        this.teacherRepo = teacherRepo;
        this.passwordEncoder = passwordEncoder;
    }

    // =========================
    // CREATE USER
    // =========================

    @Override
    public UserResponse createUser(UserCreateRequest request) {

        if (request.getRole() == RoleName.TEACHER) {
            throw new IllegalArgumentException(
                    "Create teacher accounts through Teacher Management"
            );
        }

        String username = request.getUsername().trim();
        String email = request.getEmail().trim();

        validateUsername(username, null);
        validateEmail(email, null);
        validatePassword(request.getPassword());

        User user = new User();

        user.setUsername(username);
        user.setEmail(email);
        user.setPassword(
                passwordEncoder.encode(request.getPassword())
        );
        user.setRole(request.getRole());
        user.setEnabled(true);

        return mapToResponse(userRepo.saveAndFlush(user));
    }

    // =========================
    // GET ALL USERS
    // =========================

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {

        return userRepo.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // =========================
    // GET USER BY ID
    // =========================

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {

        return mapToResponse(findUser(id));
    }

    // =========================
    // GET CURRENT USER
    // =========================

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String username) {

        return mapToResponse(findByUsername(username));
    }

    // =========================
    // UPDATE USER
    // =========================

    @Override
    public UserResponse updateUser(
            Long id,
            UserUpdateRequest request,
            String currentUsername
    ) {

        User user = findUser(id);

        String username = request.getUsername().trim();
        String email = request.getEmail().trim();

        boolean ownAccount =
                user.getUsername().equals(currentUsername);

        if (ownAccount &&
                request.getRole() != user.getRole()) {

            throw new IllegalArgumentException(
                    "You cannot change your own role"
            );
        }

        // Username is currently the JWT subject.
        // Keep it immutable to avoid token identity problems.

        if (!user.getUsername().equals(username)) {
            throw new IllegalArgumentException(
                    "Username cannot be changed"
            );
        }

        boolean linkedTeacher =
                teacherRepo.existsByUserId(id);

        if (linkedTeacher &&
                request.getRole() != RoleName.TEACHER) {

            throw new IllegalArgumentException(
                    "A linked teacher account must retain TEACHER role"
            );
        }

        if (!linkedTeacher &&
                request.getRole() == RoleName.TEACHER) {

            throw new IllegalArgumentException(
                    "Teacher accounts require a teacher profile"
            );
        }

        validateEmail(email, id);

        user.setEmail(email);
        user.setRole(request.getRole());

        return mapToResponse(userRepo.saveAndFlush(user));
    }

    // =========================
    // ENABLE / DISABLE USER
    // =========================

    @Override
    public UserResponse updateStatus(
            Long id,
            UserStatusRequest request,
            String currentUsername
    ) {

        User user = findUser(id);

        if (user.getUsername().equals(currentUsername)
                && !request.getEnabled()) {

            throw new IllegalArgumentException(
                    "You cannot disable your own account"
            );
        }

        user.setEnabled(request.getEnabled());

        // Synchronize teacher account status

        teacherRepo.findByUserId(id)
                .ifPresent(teacher -> {

                    teacher.setActive(request.getEnabled());

                    teacherRepo.save(teacher);
                });

        return mapToResponse(userRepo.saveAndFlush(user));
    }

    // =========================
    // CHANGE OWN PASSWORD
    // =========================

    @Override
    public void changePassword(
            String username,
            ChangePasswordRequest request
    ) {

        User user = findByUsername(username);

        if (!passwordEncoder.matches(
                request.getOldPassword(),
                user.getPassword())) {

            throw new IllegalArgumentException(
                    "Current password is incorrect"
            );
        }

        validateNewPassword(
                user,
                request.getNewPassword(),
                request.getConfirmPassword()
        );

        user.setPassword(
                passwordEncoder.encode(request.getNewPassword())
        );

        userRepo.save(user);
    }

    // =========================
    // ADMIN RESET PASSWORD
    // =========================

    @Override
    public void resetPassword(
            Long id,
            ResetPasswordRequest request,
            String currentUsername
    ) {

        User user = findUser(id);

        if (user.getUsername().equals(currentUsername)) {
            throw new IllegalArgumentException(
                    "Use Change Password for your own account"
            );
        }

        validateNewPassword(
                user,
                request.getNewPassword(),
                request.getConfirmPassword()
        );

        user.setPassword(
                passwordEncoder.encode(request.getNewPassword())
        );

        userRepo.save(user);
    }

    // =========================
    // HELPER METHODS
    // =========================

    private User findUser(Long id) {

        return userRepo.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found with id: " + id
                        )
                );
    }

    private User findByUsername(String username) {

        return userRepo.findByUsername(username)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"
                        )
                );
    }

    private void validateUsername(
            String username,
            Long currentId
    ) {

        if (username.length() < 3 ||
                username.length() > 50) {

            throw new IllegalArgumentException(
                    "Username must contain 3 to 50 characters"
            );
        }

        userRepo.findByUsername(username)
                .ifPresent(existing -> {

                    if (!existing.getId().equals(currentId)) {

                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Username already exists"
                        );
                    }
                });
    }

    private void validateEmail(
            String email,
            Long currentId
    ) {

        userRepo.findByEmail(email)
                .ifPresent(existing -> {

                    if (!existing.getId().equals(currentId)) {

                        throw new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Email already exists"
                        );
                    }
                });
    }

    private void validatePassword(String password) {

        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters"
            );
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Password must not exceed 72 UTF-8 bytes"
            );
        }
    }

    private void validateNewPassword(
            User user,
            String newPassword,
            String confirmPassword
    ) {

        validatePassword(newPassword);

        if (!newPassword.equals(confirmPassword)) {

            throw new IllegalArgumentException(
                    "Passwords do not match"
            );
        }

        if (passwordEncoder.matches(
                newPassword,
                user.getPassword())) {

            throw new IllegalArgumentException(
                    "New password must differ from current password"
            );
        }
    }

    // =========================
    // ENTITY TO RESPONSE DTO
    // =========================

    private UserResponse mapToResponse(User user) {

        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
